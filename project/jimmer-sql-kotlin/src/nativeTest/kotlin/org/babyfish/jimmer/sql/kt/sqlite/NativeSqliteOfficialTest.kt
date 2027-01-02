@file:OptIn(kotlin.uuid.ExperimentalUuidApi::class)

package org.babyfish.jimmer.sql.kt.sqlite

import org.babyfish.jimmer.sql.ast.Selection
import org.babyfish.jimmer.sql.ast.table.spi.BaseTableFactory
import org.babyfish.jimmer.sql.ast.table.spi.BaseTableSelectionLayout
import org.babyfish.jimmer.sql.db.k8c.k8cTestConnectionProvider
import org.babyfish.jimmer.sql.dialect.SQLiteDialect
import org.babyfish.jimmer.sql.kt.ast.expression.KNonNullExpression
import org.babyfish.jimmer.sql.kt.ast.expression.KNullableExpression
import org.babyfish.jimmer.sql.kt.ast.expression.concat
import org.babyfish.jimmer.sql.kt.ast.expression.plus
import org.babyfish.jimmer.sql.kt.ast.expression.value
import org.babyfish.jimmer.sql.kt.ast.expression.valueIn
import org.babyfish.jimmer.sql.kt.ast.query.KBaseTableProjection
import org.babyfish.jimmer.sql.kt.ast.table.KNonNullBaseTable1
import org.babyfish.jimmer.sql.kt.ast.table.KNullableBaseTable1
import org.babyfish.jimmer.sql.kt.KSqlClient
import org.babyfish.jimmer.sql.kt.cfg.newKSqlClient
import org.babyfish.jimmer.sql.kt.ast.expression.eq
import org.babyfish.jimmer.sql.kt.ast.expression.ilike
import org.babyfish.jimmer.sql.kt.ast.expression.value
import org.babyfish.jimmer.sql.kt.ast.expression.valueIn
import org.babyfish.jimmer.sql.ast.mutation.DeleteMode
import org.babyfish.jimmer.sql.ast.mutation.SaveMode
import org.babyfish.jimmer.sql.exception.ExecutionException
import kotlin.test.assertFailsWith
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import kotlin.uuid.Uuid

class NativeSqliteOfficialTest {

    @Test
    fun testFetcher() {
        val client = newSeededSqliteClient()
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
        assertEquals(listOf(1, 2, 3), store.books.map { it.edition })
        val authors = store.books.flatMap { it.authors }.map { it.firstName to it.lastName }.distinct()
        assertEquals(listOf("Samer" to "Buna"), authors)
        assertEquals(Gender.MALE, store.books.first().authors.single().gender)
        val maleIds = client.createQuery(Author::class) {
            where(table.gender eq Gender.MALE)
            select(table.id)
        }.execute()
        assertEquals(4, maleIds.size)
    }

    @Test
    fun testSaveLonely() {
        val client = newSeededSqliteClient()
        val id = Uuid.random()
        val book = Book {
            this.id = id
            name = "GraphQL in Action+"
            edition = 4
            price = 76.0
        }
        val result = client.save(book)
        assertEquals(1, result.totalAffectedRowCount)
        assertEquals(1, result.affectedRowCount(Book::class))
        val names = client.createQuery(Book::class) {
            where(table.id eq id)
            select(table.name)
        }.execute()
        assertEquals(listOf("GraphQL in Action+"), names)
    }

    @Test
    fun testShallowTreeAndDeepTree() {
        val client = newSeededSqliteClient()
        val bookId = Uuid.random()
        val storeId = Uuid.random()
        val author1Id = Uuid.random()
        val author2Id = Uuid.random()
        val result = client.save(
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
        assertEquals(4, result.totalAffectedRowCount)
        assertEquals(1, result.affectedRowCount(Book::class))
        assertEquals(2, result.affectedRowCount(Book::authors))
        val fetched = client.createQuery(Book::class) {
            where(table.id eq bookId)
            select(
                table.fetchBy {
                    name()
                    store { name() }
                }
            )
        }.execute().single()
        assertEquals("Amazon", fetched.store?.name)
        assertEquals("Computer Vision: Algorithms And Applications", fetched.name)

        val book2Id = Uuid.random()
        val author3Id = Uuid.random()
        val author4Id = Uuid.random()
        val deepResult = client.save(
            Book {
                id = book2Id
                name = "Machine Learning Design Patterns"
                edition = 3
                price = 36.0
                store = BookStore {
                    id = storeId
                    name = "Amazon"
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
        assertEquals(6, deepResult.totalAffectedRowCount)
        assertEquals(2, deepResult.affectedRowCount(Author::class))
        val savedAuthor = client.createQuery(Author::class) {
            where(table.id eq author3Id)
            select(
                table.fetchBy {
                    firstName()
                    lastName()
                    gender()
                }
            )
        }.execute().single()
        assertEquals("Lakshmanan", savedAuthor.firstName)
        assertEquals(Gender.MALE, savedAuthor.gender)
        val rawGender = client.createQuery(Author::class) {
            where(table.id eq author4Id)
            select(table.gender)
        }.execute().single()
        assertEquals(Gender.MALE, rawGender)
    }

    @Test
    fun testInsertOnly() {
        val client = newSeededSqliteClient()
        val storeId = Uuid.random()
        val bookId = Uuid.random()
        val authorId = Uuid.random()
        val result = client.save(
            BookStore {
                id = storeId
                name = "GitHub"
                website = "https://udlbook.github.io/udlbook/"
                books = listOf(
                    Book {
                        id = bookId
                        name = "Understanding Deep Learning"
                        edition = 1
                        price = 1.0
                        authors = listOf(
                            Author {
                                id = authorId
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
        assertEquals(4, result.totalAffectedRowCount)
        assertEquals(1, result.affectedRowCount(BookStore::class))
        assertEquals(storeId, result.modifiedEntity.books.single().store?.id)
        assertEquals(1, result.affectedRowCount(Book::class))
        assertEquals(1, result.affectedRowCount(Author::class))
        val fetched = client.createQuery(Book::class) {
            where(table.id eq bookId)
            select(
                table.fetchBy {
                    name()
                    authors { firstName() }
                }
            )
        }.execute().single()
        assertEquals("Understanding Deep Learning", fetched.name)
        assertEquals(listOf("Prince"), fetched.authors.map { it.firstName })
    }

    @Test
    fun testSqliteDml() {
        val client = newSeededSqliteClient()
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

        val deletedWithoutDissociation = client.createDelete(Book::class) {
            where(table.name ilike "Learning GraphQL%")
            disableDissociation()
        }.execute()
        assertEquals(3, deletedWithoutDissociation)

        val deletedByJoin = client.createDelete(Book::class) {
            where(table.store.name eq "MANNING")
        }.execute()
        assertEquals(6, deletedByJoin)
        val remaining = client.createQuery(Book::class) {
            select(table.id)
        }.execute()
        assertEquals(6, remaining.size)
        val manningBooks = client.createQuery(Book::class) {
            where(table.store.name eq "MANNING")
            select(table.id)
        }.execute()
        assertTrue(manningBooks.isEmpty())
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

    private fun newCustomSqliteClient(vararg statements: String): KSqlClient {
        val url = "k8c:sqlite:////tmp/jimmer_k8c_custom_${kotlin.random.Random.nextInt(1, Int.MAX_VALUE)}.db"
        val provider = k8cTestConnectionProvider(url)
        val setup = provider.openConnection()
        try {
            for (statement in statements) {
                setup.prepareStatement(statement).executeUpdate()
            }
        } finally {
            setup.close()
        }
        return newKSqlClient {
            setDialect(SQLiteDialect())
            setConnectionProvider(provider)
        }
    }

    @Test
    fun testUpsertFromStaticSelectPreservesInsertDefault() {
        for (sourceValue in listOf(false, true)) {
            val client = newCustomSqliteClient(
                "create table BOOK_STORE(ID text primary key, NAME text, WEBSITE text default 'DEFAULT', VERSION integer)"
            )
            val source = client.createBaseQuery {
                select(oneColumnProjection(value("UPDATED")))
            }.asBaseTable()
            val insert = client.createUpsert(BookStore::class, source) {
                update(table.website, if (sourceValue) sourceTable._1 else concat(table.website, value("!")))
                key(table.id, value(SqliteIds.oreillyId))
                insert(table.name, value("OReilly"))
            }
            assertEquals(1, insert.execute())
            val website = client.createQuery(BookStore::class) {
                where(table.id eq SqliteIds.oreillyId)
                select(table.website)
            }.execute()
            assertEquals(listOf("DEFAULT"), website)

            val update = client.createUpsert(BookStore::class, source) {
                update(table.website, if (sourceValue) sourceTable._1 else concat(table.website, value("!")))
                key(table.id, value(SqliteIds.oreillyId))
                insert(table.name, value("IGNORED"))
            }
            assertEquals(1, update.execute())
            val updatedWebsite = client.createQuery(BookStore::class) {
                where(table.id eq SqliteIds.oreillyId)
                select(table.website)
            }.execute()
            assertEquals(listOf(if (sourceValue) "UPDATED" else "DEFAULT!"), updatedWebsite)
        }
    }

    @Test
    fun testUpsertComputedMergeSource() {
        for (computed in listOf(false, true)) {
            val client = newCustomSqliteClient(
                "create table BOOK_STORE(ID text primary key, NAME text, WEBSITE text, VERSION integer)",
                "insert into BOOK_STORE values('${SqliteIds.oreillyId}', 'OReilly', null, 0)"
            )
            val source = client.createBaseQuery {
                select(oneColumnProjection(value(1)))
            }.asBaseTable()
            val result = client.createUpsert(BookStore::class, source) {
                key(table.id, value(SqliteIds.oreillyId))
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
    fun testConflictClauseAfterWrappedSourceSelect() {
        val client = newSeededSqliteClient()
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
    fun testFluentUpdateSubqueryNullAndOuterJoinError() {
        val client = newSeededSqliteClient()
        val updated = client.createUpdate(Book::class) {
            set(table.price, table.price + 1.0)
            where(
                table.id valueIn subQuery(Author::class) {
                    where(table.firstName eq "Alex")
                    select(table.asTableEx().books.id)
                }
            )
        }.execute()
        assertEquals(3, updated)
        val prices = client.createQuery(Book::class) {
            where(table.name eq "Learning GraphQL")
            orderBy(table.edition)
            select(table.price)
        }.execute()
        assertEquals(listOf(51.0, 56.0, 52.0), prices)

        val nullUpdated = client.createUpdate(BookStore::class) {
            set(table.website, null as String?)
        }.execute()
        assertEquals(2, nullUpdated)

        val error = assertFailsWith<ExecutionException> {
            client.createUpdate(Book::class) {
                set(table.name, concat(table.name, value("*")))
                where(table.asTableEx().outerJoinReference(Book::store).name eq "MANNING")
            }.execute()
        }
        assertTrue(error.message!!.contains("first level table joins in update statement must be rendered as 'from'"))
    }

    @Test
    fun testDeleteSubqueryAndLogicalDeleted() {
        val client = newSeededSqliteClient()
        val deleted = client.createDelete(Book::class) {
            where(
                table.id valueIn subQuery(Author::class) {
                    where(table.firstName eq "Alex")
                    select(table.asTableEx().books.id)
                }
            )
            disableDissociation()
        }.execute()
        assertEquals(3, deleted)

        val physicalClient = newSeededSqliteClient()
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

        val logicalClient = newSeededSqliteClient()
        val logicallyDeleted = logicalClient.createDelete(Employee::class) {
            where(table.departmentId eq 1L)
        }.execute()
        assertEquals(2, logicallyDeleted)
        val visible = logicalClient.createQuery(Employee::class) {
            where(table.departmentId eq 1L)
            select(table.id)
        }.execute()
        assertTrue(visible.isEmpty())
    }

    @Test
    fun testSaveGeneratedIdsForDepartmentEmployees() {
        val client = newSeededSqliteClient()
        val department = Department {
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
        val saveResult = client.save(department)
        val modified = saveResult.modifiedEntity
        assertTrue(modified.id > 1L)
        assertEquals("Develop", modified.name)
        assertEquals(0L, modified.deletedMillis)
        assertEquals(2, modified.employees.size)
        assertTrue(modified.employees.all { it.id > 2L })
        assertTrue(modified.employees.all { it.department?.id == modified.id })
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
        assertEquals(0L, saved.deletedMillis)
        assertEquals(setOf("Tom", "Nancy"), saved.employees.map { it.name }.toSet())
        assertEquals(Gender.MALE, saved.employees.first { it.name == "Tom" }.gender)
        assertEquals(saved.id, saved.employees.first().departmentId)
    }

    @Test
    fun testIssue862SingleAndBatchSaveByKey() {
        val singleClient = newSeededSqliteClient()
        val singleResult = singleClient.save(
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
        assertTrue(singleModified.id > 1L)
        assertEquals(listOf("Tom", "Nancy"), singleModified.employees.map { it.name })
        assertTrue(singleModified.employees.all { it.id > 2L })
        assertTrue(singleModified.employees.all { it.department?.id == singleModified.id })

        val batchClient = newSeededSqliteClient()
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
        assertEquals("Market", market.name)
        assertEquals(setOf("Alex", "Jessica"), market.employees.map { it.name }.toSet())
        assertTrue(market.employees.all { it.departmentId == 1L })
        val develop = batchClient.createQuery(Department::class) {
            where(table.name eq "Develop")
            select(
                table.fetchBy {
                    name()
                    employees { name() }
                }
            )
        }.execute().single()
        assertEquals(setOf("Tom", "Nancy"), develop.employees.map { it.name }.toSet())
    }

    @Test
    fun testDeleteTreeByDepth2() {
        val client = newSeededSqliteClient()
        val result = client.deleteById(TreeNode::class, 1L)
        assertEquals(24, result.totalAffectedRowCount)
        val remaining = client.createQuery(TreeNode::class) {
            select(table.id)
        }.execute()
        assertTrue(remaining.isEmpty())
    }
}
