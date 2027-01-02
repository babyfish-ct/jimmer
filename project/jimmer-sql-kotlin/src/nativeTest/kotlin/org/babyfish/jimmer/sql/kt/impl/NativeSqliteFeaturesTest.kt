package org.babyfish.jimmer.sql.kt.impl

import org.babyfish.jimmer.sql.db.DbConnection
import org.babyfish.jimmer.sql.db.DbType
import org.babyfish.jimmer.sql.db.k8c.k8cTestConnectionProvider
import org.babyfish.jimmer.sql.dialect.SQLiteDialect
import org.babyfish.jimmer.sql.kt.KSqlClient
import org.babyfish.jimmer.sql.kt.ast.expression.*
import org.babyfish.jimmer.sql.kt.cfg.newKSqlClient
import kotlin.random.Random
import kotlin.test.*

class NativeSqliteFeaturesTest {

    private fun fixture(block: (DbConnection) -> Unit): KSqlClient {
        val url = "k8c:sqlite:////tmp/jimmer_k8c_feature_${Random.nextInt(1, Int.MAX_VALUE)}.db"
        val provider = k8cTestConnectionProvider(url)
        val con = provider.openConnection()
        try {
            block(con)
        } finally {
            con.close()
        }
        return newKSqlClient {
            setDialect(SQLiteDialect())
            setConnectionProvider(provider)
        }
    }

    private fun createListSchema(con: DbConnection) {
        con.prepareStatement("create table NATIVE_LIST_PARENT (ID BIGINT PRIMARY KEY, NAME VARCHAR(64) NOT NULL)").executeUpdate()
        con.prepareStatement("create table NATIVE_LIST_CHILD (ID BIGINT PRIMARY KEY, NAME VARCHAR(64) NOT NULL, PARENT_ID BIGINT)").executeUpdate()
        con.prepareStatement("insert into NATIVE_LIST_PARENT (ID, NAME) values (?, ?)").apply {
            bind(1, 1L, DbType.LONG); bind(2, "P1", DbType.STRING); executeUpdate(); clearParameters()
            bind(1, 2L, DbType.LONG); bind(2, "P2", DbType.STRING); executeUpdate(); close()
        }
        con.prepareStatement("insert into NATIVE_LIST_CHILD (ID, NAME, PARENT_ID) values (?, ?, ?)").apply {
            bind(1, 10L, DbType.LONG); bind(2, "C1", DbType.STRING); bind(3, 1L, DbType.LONG); executeUpdate(); clearParameters()
            bind(1, 11L, DbType.LONG); bind(2, "C2", DbType.STRING); bind(3, 1L, DbType.LONG); executeUpdate(); clearParameters()
            bind(1, 12L, DbType.LONG); bind(2, "C3", DbType.STRING); bind(3, 2L, DbType.LONG); executeUpdate(); close()
        }
    }

    @Test
    fun testListFetcherLoaderAndJoins() {
        val client = fixture(::createListSchema)
        val parents = client.createQuery(NativeListParent::class) {
            select(table.fetchBy {
                name()
                children { name() }
            })
        }.execute()
        assertEquals(listOf("P1", "P2"), parents.map { it.name })
        assertEquals(listOf("C1", "C2"), parents[0].children.map { it.name })
        assertEquals(listOf("C3"), parents[1].children.map { it.name })

        val filtered = client.createQuery(NativeListParent::class) {
            where(table.children { name eq "C3" })
            select(table.id)
        }.execute()
        assertEquals(listOf(2L), filtered)

        val joined = client.createQuery(NativeListParent::class) {
            val child = table.asTableEx().children
            where(child.name eq "C1")
            select(table.name, child.name)
        }.execute()
        assertEquals(listOf("P1" to "C1"), joined.map { it._1 to it._2 })

        val parent = NativeListParent {
            id = 2L
            name = "P2"
        }
        val loaded = client.loaders.list(NativeListParent::children).batchLoad(listOf(parent))
        assertEquals(listOf("C3"), loaded[parent]?.map { it.name })
    }

    private fun createAssocSchema(con: DbConnection) {
        con.prepareStatement("create table NATIVE_ASSOC_BOOK (ID BIGINT PRIMARY KEY, NAME VARCHAR(64) NOT NULL)").executeUpdate()
        con.prepareStatement("create table NATIVE_ASSOC_AUTHOR (ID BIGINT PRIMARY KEY, NAME VARCHAR(64) NOT NULL)").executeUpdate()
        con.prepareStatement("create table NATIVE_ASSOC_BOOK_AUTHOR (BOOK_ID BIGINT NOT NULL, AUTHOR_ID BIGINT NOT NULL, PRIMARY KEY (BOOK_ID, AUTHOR_ID))").executeUpdate()
        con.prepareStatement("insert into NATIVE_ASSOC_BOOK (ID, NAME) values (?, ?)").apply {
            bind(1, 1L, DbType.LONG); bind(2, "B1", DbType.STRING); executeUpdate(); clearParameters()
            bind(1, 2L, DbType.LONG); bind(2, "B2", DbType.STRING); executeUpdate(); close()
        }
        con.prepareStatement("insert into NATIVE_ASSOC_AUTHOR (ID, NAME) values (?, ?)").apply {
            bind(1, 10L, DbType.LONG); bind(2, "A1", DbType.STRING); executeUpdate(); clearParameters()
            bind(1, 11L, DbType.LONG); bind(2, "A2", DbType.STRING); executeUpdate(); close()
        }
        con.prepareStatement("insert into NATIVE_ASSOC_BOOK_AUTHOR (BOOK_ID, AUTHOR_ID) values (?, ?)").apply {
            bind(1, 1L, DbType.LONG); bind(2, 10L, DbType.LONG); executeUpdate(); clearParameters()
            bind(1, 1L, DbType.LONG); bind(2, 11L, DbType.LONG); executeUpdate(); clearParameters()
            bind(1, 2L, DbType.LONG); bind(2, 11L, DbType.LONG); executeUpdate(); close()
        }
    }

    @Test
    fun testManyToManyFetchLoaderAndJoin() {
        val client = fixture(::createAssocSchema)
        val books = client.createQuery(NativeAssocBook::class) {
            orderBy(table.id)
            select(table.fetchBy {
                name()
                authors { name() }
            })
        }.execute()
        assertEquals(listOf("B1", "B2"), books.map { it.name })
        assertEquals(listOf("A1", "A2"), books[0].authors.map { it.name })
        assertEquals(listOf("A2"), books[1].authors.map { it.name })

        val booksByAuthor = client.createQuery(NativeAssocBook::class) {
            val author = table.asTableEx().authors
            where(author.name eq "A2")
            orderBy(table.id)
            select(table.name)
        }.execute()
        assertEquals(listOf("B1", "B2"), booksByAuthor)

        val filtered = client.createQuery(NativeAssocBook::class) {
            where(table.authors { name eq "A1" })
            select(table.id)
        }.execute()
        assertEquals(listOf(1L), filtered)
    }

    @Test
    fun testExpressionsAggregatesAndBaseQuery() {
        val client = fixture(::createListSchema)
        val like = client.createQuery(NativeListParent::class) {
            where(table.name ilike "p%")
            orderBy(table.id)
            select(table.name)
        }.execute()
        assertEquals(listOf("P1", "P2"), like)

        val negated = client.createQuery(NativeListParent::class) {
            where(table.name.notIn(listOf("P1")))
            select(table.id)
        }.execute()
        assertEquals(listOf(2L), negated)

        val counts = client.createQuery(NativeListChild::class) {
            val parent = table.parent
            groupBy(parent.id)
            having(count(table.id) gt 1L)
            select(parent.name, count(table.id))
        }.execute()
        assertEquals(1, counts.size)
        assertEquals("P1", counts[0]._1)

        val sub = client.createQuery(NativeListParent::class) {
            where(
                table.id valueIn subQuery(NativeListChild::class) {
                    where(table.name eq "C3")
                    select(table.parentId)
                }
            )
            select(table.name)
        }.execute()
        assertEquals(listOf("P2"), sub)
    }

    @Test
    fun testUpdateJoinAndDeleteDissociation() {
        val client = fixture(::createAssocSchema)
        val updated = client.createUpdate(NativeAssocBook::class) {
            set(table.name, concat(table.name, value("!")))
            where(table.authors { name eq "A2" })
        }.execute()
        assertEquals(2, updated)
        val names = client.createQuery(NativeAssocBook::class) {
            orderBy(table.id)
            select(table.name)
        }.execute()
        assertEquals(listOf("B1!", "B2!"), names)

        val deleted = client.createDelete(NativeAssocBook::class) {
            where(table.id eq 1L)
        }.execute()
        assertEquals(3, deleted)
        val remaining = client.createQuery(NativeAssocBook::class) {
            select(table.id)
        }.execute()
        assertEquals(listOf(2L), remaining)
    }

    @Test
    fun testSaveEntityGraph() {
        val client = fixture { con ->
            con.prepareStatement("create table NATIVE_LIST_PARENT (ID BIGINT PRIMARY KEY, NAME VARCHAR(64) NOT NULL)").executeUpdate()
            con.prepareStatement("create table NATIVE_LIST_CHILD (ID BIGINT PRIMARY KEY, NAME VARCHAR(64) NOT NULL, PARENT_ID BIGINT)").executeUpdate()
        }
        val parent = NativeListParent {
            id = 100L
            name = "PX"
            children = listOf(
                NativeListChild {
                    id = 1000L
                    name = "CX1"
                },
                NativeListChild {
                    id = 1001L
                    name = "CX2"
                }
            )
        }
        val result = client.save(parent)
        assertEquals(3, result.totalAffectedRowCount)
        val children = client.createQuery(NativeListChild::class) {
            where(table.parent.id eq 100L)
            orderBy(table.id)
            select(table.id, table.name)
        }.execute()
        assertEquals(listOf(1000L to "CX1", 1001L to "CX2"), children.map { it._1 to it._2 })

        val assocClient = fixture(::createAssocSchema)
        val book = NativeAssocBook {
            id = 10L
            name = "B10"
            authors = listOf(
                NativeAssocAuthor { id = 20L; name = "A20" },
                NativeAssocAuthor { id = 21L; name = "A21" }
            )
        }
        val assocResult = assocClient.save(book)
        assertEquals(5, assocResult.totalAffectedRowCount)
        val fetched = assocClient.createQuery(NativeAssocBook::class) {
            where(table.id eq 10L)
            select(table.fetchBy {
                name()
                authors { name() }
            })
        }.execute()
        assertEquals(1, fetched.size)
        assertEquals(listOf("A20", "A21"), fetched[0].authors.map { it.name })
    }

    @Test
    fun testUpdateAndDeleteByJoin() {
        val client = fixture(::createAssocSchema)
        val updated = client.createUpdate(NativeAssocBook::class) {
            set(table.name, concat(table.name, value("?")))
            where(table.authors.name eq "A2")
        }.execute()
        assertEquals(2, updated)
        val names = client.createQuery(NativeAssocBook::class) {
            orderBy(table.id)
            select(table.name)
        }.execute()
        assertEquals(listOf("B1?", "B2?"), names)

        val deleted = client.createDelete(NativeAssocBook::class) {
            where(table.authors.name eq "A1")
        }.execute()
        assertEquals(3, deleted)
        val remaining = client.createQuery(NativeAssocBook::class) {
            orderBy(table.id)
            select(table.id)
        }.execute()
        assertEquals(listOf(2L), remaining)
    }
}
