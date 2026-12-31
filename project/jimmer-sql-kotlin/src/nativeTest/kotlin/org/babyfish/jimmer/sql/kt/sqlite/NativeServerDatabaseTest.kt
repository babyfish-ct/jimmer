@file:OptIn(kotlin.uuid.ExperimentalUuidApi::class)

package org.babyfish.jimmer.sql.kt.sqlite

import org.babyfish.jimmer.sql.ast.Selection
import org.babyfish.jimmer.sql.ast.mutation.DeleteMode
import org.babyfish.jimmer.sql.ast.table.spi.BaseTableFactory
import org.babyfish.jimmer.sql.ast.table.spi.BaseTableSelectionLayout
import org.babyfish.jimmer.sql.ast.mutation.SaveMode
import org.babyfish.jimmer.sql.db.DbType
import org.babyfish.jimmer.sql.db.k8c.k8cTestConnectionProvider
import org.babyfish.jimmer.sql.kt.KSqlClient
import org.babyfish.jimmer.sql.kt.ast.expression.KNonNullExpression
import org.babyfish.jimmer.sql.kt.ast.expression.KNullableExpression
import org.babyfish.jimmer.sql.kt.ast.expression.concat
import org.babyfish.jimmer.sql.kt.ast.expression.eq
import org.babyfish.jimmer.sql.kt.ast.expression.ilike
import org.babyfish.jimmer.sql.kt.ast.expression.plus
import org.babyfish.jimmer.sql.kt.ast.expression.value
import org.babyfish.jimmer.sql.kt.ast.expression.valueIn
import org.babyfish.jimmer.sql.kt.ast.query.KBaseTableProjection
import org.babyfish.jimmer.sql.kt.ast.table.KNonNullBaseTable1
import org.babyfish.jimmer.sql.kt.ast.table.KNullableBaseTable1
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import kotlin.uuid.Uuid

abstract class AbstractNativeServerDatabaseTest(
    private val server: ServerDbKind
) {

    private fun newClient(): KSqlClient = newServerClient(server)

    @Test
    fun testRawDriverMetadataTransactionsAndSavepoints() {
        val provider = k8cTestConnectionProvider(server.url)
        val con = provider.openConnection()
        try {
            val meta = con.prepareStatement("select count(*) from book").executeQuery()
            assertTrue(meta.next())
            assertTrue(meta.get(1) is Number, "count must be numeric on $server")
            meta.close()

            con.setAutoCommit(false)
            con.prepareStatement("update book_store set name = ? where name = ?").apply {
                bind(1, "CHANGED", DbType.STRING)
                bind(2, "MANNING", DbType.STRING)
                assertEquals(1, executeUpdate())
                close()
            }
            con.rollback()

            con.prepareStatement("select name from book_store where id = ?").apply {
                bind(1, SqliteIds.manningId, DbType.UUID)
                val rs = executeQuery()
                assertTrue(rs.next())
                assertEquals("MANNING", rs.get(1), "rollback failed on $server")
                rs.close()
                close()
            }

            con.prepareStatement("update book_store set name = ? where name = ?").apply {
                bind(1, "TEMPORARY", DbType.STRING)
                bind(2, "MANNING", DbType.STRING)
                executeUpdate()
                close()
            }
            val savepoint = con.setSavepoint() ?: error("setSavepoint returned null")
            con.prepareStatement("update book_store set name = ? where name = ?").apply {
                bind(1, "ROLLED_BACK_SP", DbType.STRING)
                bind(2, "TEMPORARY", DbType.STRING)
                executeUpdate()
                close()
            }
            con.rollback(savepoint)
            con.releaseSavepoint(savepoint)
            con.commit()
            con.setAutoCommit(true)

            con.prepareStatement("select name from book_store where name = ?").apply {
                bind(1, "TEMPORARY", DbType.STRING)
                val rs = executeQuery()
                assertTrue(rs.next(), "savepoint rollback did not work on $server")
                assertEquals("TEMPORARY", rs.get(1))
                rs.close()
                close()
            }
            con.prepareStatement("update book_store set name = ? where name = ?").apply {
                bind(1, "MANNING", DbType.STRING)
                bind(2, "TEMPORARY", DbType.STRING)
                executeUpdate()
                close()
            }
        } finally {
            con.close()
        }
    }

    @Test
    fun testOfficialFetcher() {
        val client = newClient()
        val stores = client.createQuery(BookStore::class) {
            where(table.name eq "MANNING")
            select(
                table.fetchBy {
                    allScalarFields()
                    books {
                        allScalarFields()
                        authors {
                            allScalarFields()
                        }
                    }
                }
            )
        }.execute()
        assertEquals(1, stores.size)
        val store = stores.single()
        assertEquals("MANNING", store.name)
        assertEquals(0, store.version)
        assertEquals(3, store.books.size)
        assertEquals(setOf(1, 2, 3), store.books.map { it.edition }.toSet())
        val authors = store.books.flatMap { it.authors }.map { it.firstName to it.lastName }.distinct()
        assertEquals(listOf("Samer" to "Buna"), authors)
        assertEquals(Gender.MALE, store.books.first().authors.single().gender)

        val maleIds = client.createQuery(Author::class) {
            where(table.gender eq Gender.MALE)
            select(table.id)
        }.execute()
        assertEquals(4, maleIds.size)
        val danId = client.createQuery(Author::class) {
            where(table.firstName eq "Dan")
            select(table.id)
        }.execute().single()
        assertEquals(Uuid.parse("c14665c8-c689-4ac7-b8cc-6f065b8d835d"), danId)
    }

    @Test
    fun testOfficialSaveGraphs() {
        val client = newClient()
        val lonelyId = Uuid.random()
        val lonely = client.save(
            Book {
                id = lonelyId
                name = "GraphQL in Action+"
                edition = 4
                price = 76.0
            }
        )
        assertEquals(1, lonely.totalAffectedRowCount)
        assertEquals(listOf("GraphQL in Action+"), client.createQuery(Book::class) {
            where(table.id eq lonelyId)
            select(table.name)
        }.execute())

        val bookId = Uuid.random()
        val storeId = Uuid.random()
        val author1Id = client.createQuery(Author::class) {
            where(table.firstName eq "Eve")
            select(table.id)
        }.execute().single()
        val author2Id = client.createQuery(Author::class) {
            where(table.firstName eq "Alex")
            select(table.id)
        }.execute().single()
        val shallow = client.save(
            Book {
                id = bookId
                name = "Computer Vision: Algorithms And Applications"
                edition = 3
                price = 52.0
                store = BookStore {
                    id = storeId
                    name = "Amazon"
                }
                authors = listOf(
                    Author { id = author1Id },
                    Author { id = author2Id }
                )
            }
        )
        assertEquals(4, shallow.totalAffectedRowCount)
        assertEquals(1, shallow.affectedRowCount(Book::class))
        assertEquals(2, shallow.affectedRowCount(Book::authors))

        val deepBookId = Uuid.random()
        val deepStoreId = Uuid.random()
        val author3Id = Uuid.random()
        val author4Id = Uuid.random()
        val deep = client.save(
            Book {
                id = deepBookId
                name = "Machine Learning Design Patterns"
                edition = 3
                price = 36.0
                store = BookStore {
                    id = deepStoreId
                    name = "Packt"
                }
                authors = listOf(
                    Author {
                        id = author3Id
                        firstName = "Lakshmanan"
                        lastName = "Valliappa"
                        gender = Gender.MALE
                    },
                    Author {
                        id = author4Id
                        firstName = "Munn"
                        lastName = "Michael"
                        gender = Gender.MALE
                    }
                )
            }
        )
        assertEquals(6, deep.totalAffectedRowCount)
        assertEquals(2, deep.affectedRowCount(Author::class))

        val fetched = client.createQuery(Book::class) {
            where(table.id eq bookId)
            select(
                table.fetchBy {
                    name()
                    store { name() }
                    authors { firstName() }
                }
            )
        }.execute().single()
        assertEquals("Amazon", fetched.store?.name)
        assertEquals("Computer Vision: Algorithms And Applications", fetched.name)
        assertEquals(setOf("Eve", "Alex"), fetched.authors.map { it.firstName }.toSet())

        val fetchedDeep = client.createQuery(Book::class) {
            where(table.id eq deepBookId)
            select(
                table.fetchBy {
                    name()
                    authors {
                        firstName()
                        lastName()
                        gender()
                    }
                }
            )
        }.execute().single()
        assertEquals(
            setOf("Lakshmanan" to Gender.MALE, "Munn" to Gender.MALE),
            fetchedDeep.authors.map { it.firstName to it.gender }.toSet()
        )
        val fetchedDeepStore = client.createQuery(Book::class) {
            where(table.id eq deepBookId)
            select(table.fetchBy { store { name() } })
        }.execute().single()
        assertEquals("Packt", fetchedDeepStore.store?.name)

        val insertOnlyStoreId = Uuid.random()
        val insertOnlyBookId = Uuid.random()
        val insertOnlyAuthorId = Uuid.random()
        val insertOnly = client.save(
            BookStore {
                id = insertOnlyStoreId
                name = "GitHub"
                website = "https://udlbook.github.io/udlbook/"
                books = listOf(
                    Book {
                        id = insertOnlyBookId
                        name = "Understanding Deep Learning"
                        edition = 1
                        price = 1.0
                        authors = listOf(
                            Author {
                                id = insertOnlyAuthorId
                                firstName = "Prince"
                                lastName = "Simon"
                                gender = Gender.MALE
                            }
                        )
                    }
                )
            },
            SaveMode.INSERT_ONLY
        )
        assertEquals(4, insertOnly.totalAffectedRowCount)
        assertEquals(1, insertOnly.affectedRowCount(BookStore::class))
        assertEquals(1, insertOnly.affectedRowCount(Book::class))
        assertEquals(1, insertOnly.affectedRowCount(Author::class))
        assertEquals(insertOnlyStoreId, insertOnly.modifiedEntity.books.single().store?.id)
        val insertOnlyFetched = client.createQuery(Book::class) {
            where(table.id eq insertOnlyBookId)
            select(
                table.fetchBy {
                    name()
                    authors { firstName() }
                }
            )
        }.execute().single()
        assertEquals("Understanding Deep Learning", insertOnlyFetched.name)
        assertEquals(listOf("Prince"), insertOnlyFetched.authors.map { it.firstName })
    }

    @Test
    fun testOfficialFluentDmlAndJoinUpdateDelete() {
        val client = newClient()
        val updated = client.createUpdate(Book::class) {
            set(table.name, concat(table.name, value("*")))
            where(table.name ilike "Learning GraphQL")
        }.execute()
        assertEquals(3, updated)

        val updatedByJoin = client.createUpdate(Author::class) {
            set(table.firstName, concat(table.firstName, value("*")))
            where(table.asTableEx().books.store.name eq "MANNING")
        }.execute()
        assertEquals(1, updatedByJoin)
        val firstNames = client.createQuery(Author::class) {
            where(table.firstName eq "Samer*")
            select(table.firstName)
        }.execute()
        assertEquals(listOf("Samer*"), firstNames)

        val samerId = client.createQuery(Author::class) {
            where(table.firstName eq "Samer*")
            select(table.id)
        }.execute().single()
        val simpleUpdated = client.createUpdate(Author::class) {
            set(table.lastName, "Sammer")
            where(table.id eq samerId)
        }.execute()
        assertEquals(1, simpleUpdated)
        val samerLastName = client.createQuery(Author::class) {
            where(table.id eq samerId)
            select(table.lastName)
        }.execute()
        assertEquals(listOf("Sammer"), samerLastName)

        val websiteUpdated = client.createUpdate(BookStore::class) {
            set(table.website, "https://example.com")
        }.execute()
        assertEquals(2, websiteUpdated)
        val nullUpdated = client.createUpdate(BookStore::class) {
            set(table.website, null as String?)
        }.execute()
        assertEquals(2, nullUpdated)

        val priceUpdated = client.createUpdate(Book::class) {
            set(table.price, table.price + 1.0)
            where(
                table.id valueIn subQuery(Author::class) {
                    where(table.firstName eq "Alex")
                    select(table.asTableEx().books.id)
                }
            )
        }.execute()
        assertEquals(3, priceUpdated)
        val prices = client.createQuery(Book::class) {
            where(table.name eq "Learning GraphQL*")
            orderBy(table.edition)
            select(table.price)
        }.execute()
        assertEquals(listOf(51.0, 56.0, 52.0), prices)

        val deletedWithoutDissociation = client.createDelete(Book::class) {
            where(table.name ilike "Learning GraphQL*")
            disableDissociation()
        }.execute()
        assertEquals(3, deletedWithoutDissociation)

        val deletedByJoin = client.createDelete(Book::class) {
            where(table.store.name eq "MANNING")
        }.execute()
        assertEquals(6, deletedByJoin)
        val manningBooks = client.createQuery(Book::class) {
            where(table.store.name eq "MANNING")
            select(table.id)
        }.execute()
        assertTrue(manningBooks.isEmpty())

        val deleteBySubQuery = newClient().createDelete(Book::class) {
            where(
                table.id valueIn subQuery(Author::class) {
                    where(table.firstName eq "Alex")
                    select(table.asTableEx().books.id)
                }
            )
            disableDissociation()
        }.execute()
        assertEquals(3, deleteBySubQuery)
    }

    private fun <T : Any> oneColumnProjection(
        expr: KNonNullExpression<T>
    ): KBaseTableProjection<
        KNonNullBaseTable1<KNonNullExpression<T>, KNullableExpression<T>>,
        KNullableBaseTable1<KNullableExpression<T>>
        > = object : KBaseTableProjection<
        KNonNullBaseTable1<KNonNullExpression<T>, KNullableExpression<T>>,
        KNullableBaseTable1<KNullableExpression<T>>
        > {
        override fun getSelections(): List<Selection<*>> = listOf(expr)

        override fun getBaseTableFactory(): BaseTableFactory<
            KNonNullBaseTable1<KNonNullExpression<T>, KNullableExpression<T>>,
            KNullableBaseTable1<KNullableExpression<T>>
            > = error("Not used by native base query tests")

        override fun getSelectionLayout(): BaseTableSelectionLayout =
            error("Not used by native base query tests")
    }

    @Test
    fun testOfficialUpdateOnlyUpsertPreservesInsertDefault() {
        val client = newClient()
        val source = client.createBaseQuery {
            select(oneColumnProjection(value("UPDATED")))
        }.asBaseTable()
        for (sourceValue in listOf(false, true)) {
            val targetId = Uuid.random()
            val name = "Server-Store-${sourceValue}"
            val insert = client.createUpsert(BookStore::class, source) {
                update(
                    table.website,
                    if (sourceValue) sourceTable._1 else concat(table.website, value("!"))
                )
                key(table.id, value(targetId))
                insert(table.name, value(name))
            }
            assertEquals(1, insert.execute())
            val insertedWebsite = client.createQuery(BookStore::class) {
                where(table.id eq targetId)
                select(table.website)
            }.execute()
            assertEquals(listOf("DEFAULT"), insertedWebsite)

            val update = client.createUpsert(BookStore::class, source) {
                update(
                    table.website,
                    if (sourceValue) sourceTable._1 else concat(table.website, value("!"))
                )
                key(table.id, value(targetId))
                insert(table.name, value("IGNORED"))
            }
            assertEquals(1, update.execute())
            val updatedWebsite = client.createQuery(BookStore::class) {
                where(table.id eq targetId)
                select(table.website)
            }.execute()
            assertEquals(
                listOf(if (sourceValue) "UPDATED" else "DEFAULT!"),
                updatedWebsite
            )
        }
    }

    @Test
    fun testOfficialUpsertComputedMergeSource() {
        val client = newClient()
        val source = client.createBaseQuery {
            select(oneColumnProjection(value(1)))
        }.asBaseTable()
        for (computed in listOf(false, true)) {
            val result = client.createUpsert(BookStore::class, source) {
                key(table.id, value(SqliteIds.oreillyId))
                insert(table.name, value("O'REILLY"))
                merge(table.version, if (computed) sourceTable._1 + 1 else sourceTable._1)
            }
            assertEquals(1, result.execute())
            val versions = client.createQuery(BookStore::class) {
                where(table.id eq SqliteIds.oreillyId)
                select(table.version)
            }.execute()
            assertEquals(listOf(if (computed) 2 else 1), versions)
        }
    }

    @Test
    fun testOfficialConflictClauseAfterWrappedSourceSelect() {
        val client = newClient()
        val source = client.createBaseQuery(Book::class) {
            where(table.id eq SqliteIds.learningGraphQLId1)
            selections.add(table.storeId).add(table.name)
        }.asBaseTable()
        val result = client.createUpsert(BookStore::class, source) {
            key(table.id, sourceTable._1)
            merge(table.name, sourceTable._2)
        }
        assertEquals(1, result.execute())
        val names = client.createQuery(BookStore::class) {
            where(table.id eq SqliteIds.oreillyId)
            select(table.name)
        }.execute()
        assertEquals(listOf("Learning GraphQL"), names)
    }

    @Test
    fun testOfficialSaveByKeyAndGeneratedIds() {
        val client = newClient()
        val singleResult = client.save(
            Department {
                name = "Develop"
                employees = listOf(
                    Employee {
                        name = "Tom"
                        gender = Gender.MALE
                    },
                    Employee {
                        name = "Nancy"
                        gender = Gender.FEMALE
                    }
                )
            }
        )
        val singleModified = singleResult.modifiedEntity
        assertTrue(singleModified.id > 1L, "generated department id was ${singleModified.id} on $server")
        assertEquals("Develop", singleModified.name)
        assertEquals(0L, singleModified.deletedMillis)
        assertEquals(2, singleModified.employees.size)
        assertTrue(singleModified.employees.all { it.id > 2L }, "generated employee ids on $server")
        assertTrue(singleModified.employees.all { it.department?.id == singleModified.id })

        val saved = client.createQuery(Department::class) {
            where(table.name eq "Develop")
            select(
                table.fetchBy {
                    name()
                    deletedMillis()
                    employees {
                        name()
                        gender()
                        departmentId()
                        deletedMillis()
                    }
                }
            )
        }.execute().single()
        assertEquals("Develop", saved.name)
        assertEquals(setOf("Tom", "Nancy"), saved.employees.map { it.name }.toSet())
        assertEquals(Gender.MALE, saved.employees.first { it.name == "Tom" }.gender)

        val batchClient = newClient()
        val batchResult = batchClient.saveEntities(
            listOf(
                Department {
                    name = "Develop"
                    employees = listOf(
                        Employee {
                            name = "Tom"
                            gender = Gender.MALE
                        },
                        Employee {
                            name = "Nancy"
                            gender = Gender.FEMALE
                        }
                    )
                },
                Department {
                    name = "Market"
                    employees = listOf(
                        Employee {
                            name = "Alex"
                            gender = Gender.MALE
                        },
                        Employee {
                            name = "Jessica"
                            gender = Gender.FEMALE
                        }
                    )
                }
            )
        )
        assertEquals(1L, batchResult.items[1].modifiedEntity.id)
        val market = batchClient.createQuery(Department::class) {
            where(table.name eq "Market")
            select(
                table.fetchBy {
                    name()
                    employees {
                        name()
                        departmentId()
                    }
                }
            )
        }.execute().single()
        assertEquals(setOf("Alex", "Jessica"), market.employees.map { it.name }.toSet())
        assertTrue(market.employees.all { it.departmentId == 1L })
    }

    @Test
    fun testOfficialLogicalAndPhysicalDelete() {
        val physicalClient = newClient()
        val physicallyDeleted = physicalClient.createDelete(Employee::class) {
            setMode(DeleteMode.PHYSICAL)
            where(table.departmentId eq 1L)
        }.execute()
        assertEquals(2, physicallyDeleted)
        val remaining = physicalClient.createQuery(Employee::class) {
            where(table.departmentId eq 1L)
            select(table.id)
        }.execute()
        assertTrue(remaining.isEmpty())

        val logicalClient = newClient()
        val logicallyDeleted = logicalClient.createDelete(Employee::class) {
            where(table.departmentId eq 1L)
        }.execute()
        assertEquals(2, logicallyDeleted)
        val visible = logicalClient.createQuery(Employee::class) {
            where(table.departmentId eq 1L)
            select(table.id)
        }.execute()
        assertTrue(visible.isEmpty())
        val provider = k8cTestConnectionProvider(server.url)
        val con = provider.openConnection()
        try {
            val rs = con.prepareStatement("select count(*) from employee where deleted_millis <> 0").executeQuery()
            assertTrue(rs.next())
            assertEquals(2, (rs.get(1) as Number).toInt())
            rs.close()
        } finally {
            con.close()
        }
    }

    @Test
    fun testOfficialTreeCascadeDelete() {
        val client = newClient()
        val result = client.deleteById(TreeNode::class, 1L)
        assertEquals(24, result.totalAffectedRowCount)
        val remaining = client.createQuery(TreeNode::class) {
            select(table.id)
        }.execute()
        assertTrue(remaining.isEmpty())
    }
}

class PostgresNativeServerDatabaseTest : AbstractNativeServerDatabaseTest(ServerDbKind.POSTGRESQL)

class MySqlNativeServerDatabaseTest : AbstractNativeServerDatabaseTest(ServerDbKind.MYSQL)

class MariaDbNativeServerDatabaseTest : AbstractNativeServerDatabaseTest(ServerDbKind.MARIADB)
