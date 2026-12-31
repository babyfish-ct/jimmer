package org.babyfish.jimmer.sql.ast.expr

import org.babyfish.jimmer.sql.ast.LikeMode
import org.babyfish.jimmer.sql.db.DbType
import org.babyfish.jimmer.sql.db.SqlRenderContext
import kotlin.test.Test
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertTrue
import kotlin.test.assertEquals

class ExpressionCoreTest {

    private fun render(block: (SqlRenderContext) -> Unit): SqlRenderContext =
        SqlRenderContext().also(block)

    @Test
    fun testPredicatesAndParameters() {
        val id = ColumnExpression<Long>("t.id", DbType.LONG)
        val active = id.eq(Expressions.constant(7L, DbType.LONG))
            .and(id.gt(Expressions.constant(0L, DbType.LONG)))
        val predicate = active.and(
            id.isNotNull().and(
                id.notInList(
                    listOf(
                        Expressions.constant(1L, DbType.LONG),
                        Expressions.constant(2L, DbType.LONG)
                    )
                )
            )
        )
        val context = render { predicate.render(it) }
        assertEquals(
            "(((t.id = ?) and (t.id > ?)) and (t.id is not null and t.id not in (?, ?)))",
            context.buildCommand().sql
        )
        assertEquals(4, context.buildCommand().parameters.size)
        assertEquals(7L, context.buildCommand().parameters[0].value)
        assertEquals(2L, context.buildCommand().parameters[3].value)
    }

    @Test
    fun testCoalesceCaseAggregationLikeAndTuple() {
        val name = ColumnExpression<String>("t.name", DbType.STRING)
        val expr = name.coalesce(Expressions.constant("unknown", DbType.STRING))
        val case = CaseExpression(
            listOf(WhenClause<Any?>(name.isNull(), Expressions.constant("empty"))),
            elseExpression = @Suppress("UNCHECKED_CAST") (name as ExpressionNode<Any?>)
        )
        val aggregate = Expressions.countDistinct(name)
        val tuple = Expressions.tuple(name, aggregate, expr, case)
        val context = render {
            tuple.render(it)
            it.append(" where ")
            name.like(Expressions.constant("%x%"), LikeMode.ANYWHERE).render(it)
        }
        assertEquals(
            "(t.name, count(distinct t.name), coalesce(t.name, ?), case when t.name is null then ? else t.name end) where t.name like ?",
            context.buildCommand().sql
        )
        assertEquals(listOf("unknown", "empty", "%x%"), context.buildCommand().parameters.map { it.value })
        assertEquals("coalesce(t.name, ?)", render { name.coalesce(Expressions.constant(null)).render(it) }.toString())
    }
}

class QueryMutationCoreTest {

    @Test
    fun testSelectQueryRendering() {
        val id = ColumnExpression<Long>("b.id", DbType.LONG)
        val title = ColumnExpression<String>("b.title", DbType.STRING)
        val authorId = ColumnExpression<Long>("a.id", DbType.LONG)
        val query = SelectQueryBuilder(listOf(id, title))
            .distinct()
            .from("book", "b")
            .join("author", "a", JoinKind.LEFT, id.eq(authorId))
            .where(id.gt(Expressions.constant(10L, DbType.LONG)))
            .groupBy(title)
            .having(Expressions.count().gt(Expressions.constant(1L, DbType.LONG)))
            .orderBy(title, descending = true, nullsFirst = false)
            .limit(20)
            .offset(40)
            .forUpdate()
        val command = query.build()
        assertEquals(
            "select distinct b.id, b.title from book b left join author a on (b.id = a.id) where (b.id > ?) group by b.title having (count(*) > ?) order by b.title desc nulls last limit ? offset ? for update",
            command.sql
        )
        assertEquals(listOf(10L, 1L, 20L, 40L), command.parameters.map { it.value })
    }

    @Test
    fun testMutationRendering() {
        val name = ColumnExpression<String>("name", DbType.STRING)
        val insert = InsertBuilder(
            "book",
            listOf("id", "name"),
            listOf(Expressions.constant(1L, DbType.LONG), Expressions.constant("a", DbType.STRING))
        ).returning("id").build()
        assertEquals("insert into book (id, name) values (?, ?) returning id", insert.sql)
        assertEquals(listOf(1L, "a"), insert.parameters.map { it.value })

        val update = UpdateBuilder("book")
            .set("name", Expressions.constant("b", DbType.STRING))
            .where(ColumnExpression<Long>("id", DbType.LONG).eq(Expressions.constant(1L, DbType.LONG)))
            .returning("name")
            .build()
        assertEquals("update book set name = ? where (id = ?) returning name", update.sql)
        assertEquals(listOf("b", 1L), update.parameters.map { it.value })

        val delete = DeleteBuilder("book")
            .where(ColumnExpression<Long>("id", DbType.LONG).eq(Expressions.constant(1L, DbType.LONG)))
            .build()
        assertEquals("delete from book where (id = ?)", delete.sql)

        val upsert = UpsertBuilder(
            "book",
            listOf("id"),
            listOf("id", "name"),
            listOf(Expressions.constant(1L, DbType.LONG), Expressions.constant("x", DbType.STRING)),
            listOf("name" to Expressions.constant("updated", DbType.STRING))
        ).build()
        assertEquals(
            "insert into book (id, name) values (?, ?) on conflict (id) do update set name = ?",
            upsert.sql
        )
        assertEquals(listOf(1L, "x", "updated"), upsert.parameters.map { it.value })
    }
}

class EntityListCommonTest {

    @Test
    fun testEntityListContract() {
        val list = org.babyfish.jimmer.sql.ast.impl.mutation.EntityList<String>()
        list.add("a")
        list.add("b")
        assertEquals(2, list.size)
        assertTrue(list.contains("a"))
        assertTrue(list.containsAll(listOf("a", "b")))
        val items = list.items().toList()
        assertEquals(2, items.size)
        assertEquals("a", items[0].getEntity())
        assertEquals(listOf("a"), items[0].getOriginalEntities().toList())
        assertFailsWith<UnsupportedOperationException> { list.clear() }
    }
}

class IdPairsCommonTest {
    @Test
    fun testTupleIdPairs() {
        val idPairs = org.babyfish.jimmer.sql.ast.impl.mutation.IdPairs.of(
            org.babyfish.jimmer.sql.ast.tuple.Tuple2<Any?, Any?>(1L, "a"),
            org.babyfish.jimmer.sql.ast.tuple.Tuple2<Any?, Any?>(1L, "b"),
            org.babyfish.jimmer.sql.ast.tuple.Tuple2<Any?, Any?>(2L, "c")
        )
        assertFalse(idPairs.isEmpty())
        assertEquals(3, idPairs.tuples().size)
        val entries = idPairs.entries().associate { it._1 to it._2 }
        assertEquals(setOf("a", "b"), entries[1L]!!.toSet())
        assertEquals(setOf("c"), entries[2L]!!.toSet())
        val noTarget = org.babyfish.jimmer.sql.ast.impl.mutation.NoTargetEntityIdPairsImpl(idPairs)
        assertFalse(noTarget.tuples().isNotEmpty())
        assertTrue(noTarget.tuples().isEmpty())
        assertEquals(2, noTarget.entries().size)
    }
}
