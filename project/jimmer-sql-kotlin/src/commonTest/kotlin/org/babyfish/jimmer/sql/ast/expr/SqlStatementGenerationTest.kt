package org.babyfish.jimmer.sql.ast.expr

import org.babyfish.jimmer.sql.db.DbType
import org.babyfish.jimmer.sql.db.SqlCommand
import org.babyfish.jimmer.sql.db.SqlParameter
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertSame

class SqlStatementGenerationTest {

    private val bookId = ColumnExpression<Long>("b.id", DbType.LONG)
    private val bookTitle = ColumnExpression<String>("b.title", DbType.STRING)
    private val authorId = ColumnExpression<Long>("a.id", DbType.LONG)

    @Test
    fun testSelectWithAllJoinKindsAndClauses() {
        val command = SelectQueryBuilder(listOf(bookId, bookTitle))
            .distinct()
            .from("book", "b")
            .join("author", "a", JoinKind.LEFT, bookId.eq(authorId))
            .join("category", null, JoinKind.INNER, null)
            .join("publisher", "p", JoinKind.RIGHT, null)
            .join("audit_log", "l", JoinKind.FULL, null)
            .join("tag_x", "x", JoinKind.CROSS, null)
            .where(bookId.gt(Expressions.constant(10L, DbType.LONG)))
            .where(bookTitle.like(Expressions.constant("%kotlin%", DbType.STRING)))
            .groupBy(bookTitle, bookId)
            .having(Expressions.count().gt(Expressions.constant(1L, DbType.LONG)))
            .orderBy(bookTitle, descending = true, nullsFirst = true)
            .orderBy(bookId, descending = false, nullsFirst = false)
            .orderBy(authorId, descending = false, nullsFirst = null)
            .build()

        assertEquals(
            "select distinct b.id, b.title from book b " +
                "left join author a on (b.id = a.id) " +
                "inner join category " +
                "right join publisher p " +
                "full join audit_log l " +
                "cross join tag_x x " +
                "where ((b.id > ?) and b.title like ?) " +
                "group by b.title, b.id " +
                "having (count(*) > ?) " +
                "order by b.title desc nulls first, b.id asc nulls last, a.id asc",
            command.sql
        )
        assertEquals(listOf(10L, "%kotlin%", 1L), command.parameters.map { it.value })
    }

    @Test
    fun testSelectWithoutFromOrJoinsAndNullWhereDoesNotClearPredicate() {
        val withoutFrom = SelectQueryBuilder(listOf(bookTitle)).build()
        assertEquals("select b.title", withoutFrom.sql)
        assertEquals(emptyList(), withoutFrom.parameters)

        val withNullWhere = SelectQueryBuilder(listOf(bookId))
            .from("book", "b")
            .where(bookId.gt(Expressions.constant(1L, DbType.LONG)))
            .where(null)
            .build()
        assertEquals("select b.id from book b where (b.id > ?)", withNullWhere.sql)
        assertEquals(listOf(1L), withNullWhere.parameters.map { it.value })
    }

    @Test
    fun testSelectLimitOffsetAndForUpdate() {
        val command = SelectQueryBuilder(listOf(bookId))
            .from("book", "b")
            .limit(20)
            .offset(40)
            .forUpdate()
            .build()
        assertEquals("select b.id from book b limit ? offset ? for update", command.sql)
        assertEquals(listOf(20L, 40L), command.parameters.map { it.value })

        val disabled = SelectQueryBuilder(listOf(bookId))
            .from("book", "b")
            .limit(null)
            .offset(null)
            .forUpdate(false)
            .build()
        assertEquals("select b.id from book b", disabled.sql)
    }

    @Test
    fun testInsertBuilderAndValidation() {
        val insert = InsertBuilder(
            "book",
            listOf("id", "name"),
            listOf(
                Expressions.constant(1L, DbType.LONG),
                Expressions.constant("Kotlin", DbType.STRING)
            )
        )
            .returning("id", "name")
            .build()
        assertEquals(
            "insert into book (id, name) values (?, ?) returning id, name",
            insert.sql
        )
        assertEquals(listOf(1L, "Kotlin"), insert.parameters.map { it.value })

        val noColumns = InsertBuilder("book", emptyList(), emptyList()).returning("id").build()
        assertEquals("insert into book values () returning id", noColumns.sql)

        assertFailsWith<IllegalArgumentException> {
            InsertBuilder(
                "book",
                listOf("id", "name"),
                listOf(Expressions.constant(1L, DbType.LONG))
            )
        }
    }

    @Test
    fun testUpdateAndDeleteBuilders() {
        val update = UpdateBuilder("book")
            .set("name", Expressions.constant("Changed", DbType.STRING))
            .set("price", Expressions.constant(9L, DbType.LONG))
            .where(bookId.eq(Expressions.constant(1L, DbType.LONG)))
            .returning("name", "price")
            .build()
        assertEquals(
            "update book set name = ?, price = ? where (b.id = ?) returning name, price",
            update.sql
        )
        assertEquals(listOf("Changed", 9L, 1L), update.parameters.map { it.value })

        assertFailsWith<IllegalStateException> {
            UpdateBuilder("book").build()
        }

        val deleteWithWhere = DeleteBuilder("book")
            .where(bookId.eq(Expressions.constant(1L, DbType.LONG)))
            .returning("id")
            .build()
        assertEquals("delete from book where (b.id = ?) returning id", deleteWithWhere.sql)
        assertEquals(listOf(1L), deleteWithWhere.parameters.map { it.value })

        val deleteAll = DeleteBuilder("book").build()
        assertEquals("delete from book", deleteAll.sql)
        assertEquals(emptyList(), deleteAll.parameters)
    }

    @Test
    fun testUpsertBuilderVariantsAndValidation() {
        val doNothing = UpsertBuilder(
            "book",
            listOf("id", "name"),
            listOf("id", "name"),
            listOf(
                Expressions.constant(1L, DbType.LONG),
                Expressions.constant("Kotlin", DbType.STRING)
            ),
            emptyList()
        ).build()
        assertEquals(
            "insert into book (id, name) values (?, ?) on conflict (id, name) do nothing",
            doNothing.sql
        )
        assertEquals(listOf(1L, "Kotlin"), doNothing.parameters.map { it.value })

        val update = UpsertBuilder(
            "book",
            listOf("id"),
            listOf("id", "name"),
            listOf(
                Expressions.constant(1L, DbType.LONG),
                Expressions.constant("A", DbType.STRING)
            ),
            listOf(
                "name" to Expressions.constant("B", DbType.STRING),
                "price" to Expressions.constant(2L, DbType.LONG)
            )
        ).build()
        assertEquals(
            "insert into book (id, name) values (?, ?) on conflict (id) do update set name = ?, price = ?",
            update.sql
        )
        assertEquals(listOf(1L, "A", "B", 2L), update.parameters.map { it.value })

        assertFailsWith<IllegalStateException> {
            UpsertBuilder(
                "book",
                emptyList(),
                listOf("id"),
                listOf(Expressions.constant(1L, DbType.LONG)),
                emptyList()
            ).build()
        }
        assertFailsWith<IllegalArgumentException> {
            UpsertBuilder(
                "book",
                listOf("id"),
                listOf("id", "name"),
                listOf(Expressions.constant(1L, DbType.LONG)),
                emptyList()
            ).build()
        }
    }

    @Test
    fun testSqlCommandBuilderAndRenderContextGeneration() {
        val prefix = org.babyfish.jimmer.sql.db.SqlCommandBuilder()
            .append("id = ")
            .parameter(7L, DbType.LONG)
        val builder = org.babyfish.jimmer.sql.db.SqlCommandBuilder()
            .append("select * from book where ")
            .appendSql(prefix)
            .space()
            .appendPlaceholder("and flag", true, DbType.BOOLEAN)
            .appendPlaceholder(" and note = ?", "x", DbType.STRING)
        val command = builder.build()
        assertEquals(
            "select * from book where id = ? and flag and note = ?",
            command.sql
        )
        assertEquals(listOf(7L, true, "x"), command.parameters.map { it.value })
        assertEquals(listOf(1, 2, 3), command.parameters.map { it.index })
        assertEquals(command.sql, builder.toString())
        assertEquals(command.sql.length, builder.length)
        assertEquals(3, builder.parameterCount)

        val context = org.babyfish.jimmer.sql.db.SqlRenderContext("h2")
            .append("select a, b from t where id = ")
            .bindSql("coalesce(id, ?)", 5L, DbType.LONG)
            .space()
            .appendFragment(
                org.babyfish.jimmer.sql.db.SqlFragment(
                    "and name = ?",
                    org.babyfish.jimmer.sql.db.ParameterList.of(
                        SqlParameter(1, "x", DbType.STRING)
                    )
                )
            )
        val preview = context.preview()
        assertEquals("select a, b from t where id = coalesce(id, ?) and name = ?", preview.sql)
        assertEquals("select a, b from t where id = coalesce(id, 5) and name = 'x'", preview.formattedSql)
        assertEquals("h2", context.dialectName)

        val pretty = org.babyfish.jimmer.sql.db.SqlRenderContext()
            .append("select a, b from t")
            .preview(pretty = true)
        assertEquals("select a,\n  b from t", pretty.formattedSql)
    }

    @Test
    fun testSqlFormatterKeepsQuestionMarksInsideQuotes() {
        val command = SqlCommand(
            "select '?' as q1, \"?\" as q2, `?` as q3, 'O''Reilly ?' as q4, ? as p",
            listOf(SqlParameter(1, 42L, DbType.LONG))
        )
        assertEquals(
            "select '?' as q1, \"?\" as q2, `?` as q3, 'O''Reilly ?' as q4, 42 as p",
            org.babyfish.jimmer.sql.db.SqlFormatter.format(command)
        )
        val bytes = org.babyfish.jimmer.sql.db.SqlFormatter.format(
            SqlCommand("select ?", listOf(SqlParameter(1, byteArrayOf(0x0f, 0xa0.toByte()))))
        )
        assertEquals("select '0x0fa0'", bytes)

        val frag = org.babyfish.jimmer.sql.db.SqlFragment(
            "where id = ?",
            org.babyfish.jimmer.sql.db.ParameterList.of(
                SqlParameter(1, 1L, DbType.LONG)
            )
        )
        assertEquals(1, frag.toCommand().parameters.size)
        val withExtra = frag.parameters.plus(SqlParameter(2, 2L, DbType.LONG))
        assertEquals(2, withExtra.size)
        assertEquals(2L, withExtra[1].value)
    }

    @Test
    fun testRenderContextBuildIsStableAndIsolated() {
        val context = org.babyfish.jimmer.sql.db.SqlRenderContext()
            .append("select ?")
            .bind(1L, DbType.LONG)
        val first = context.buildCommand()
        val second = context.buildCommand()
        assertEquals(first, second)
        assertEquals(1, context.parameterList.size)
        val builder = org.babyfish.jimmer.sql.db.SqlCommandBuilder()
            .append("a").space().append('b').newLine().indent(1).append("c")
        assertEquals("a b\n  c", builder.build().sql)
    }

    @Test
    fun testExpressionNodesGenerationEdgeCases() {
        val n = ColumnExpression<Int>("t.n", DbType.INT)
        val eqCtx = org.babyfish.jimmer.sql.db.SqlRenderContext()
        n.eq(Expressions.constant(1, DbType.INT)).render(eqCtx)
        assertEquals("(t.n = ?)", eqCtx.buildCommand().sql)
        assertEquals(listOf(1), eqCtx.buildCommand().parameters.map { it.value })

        val range = n.gt(Expressions.constant(1, DbType.INT))
            .and(n.le(Expressions.constant(5, DbType.INT)))
        val rangeCtx = org.babyfish.jimmer.sql.db.SqlRenderContext()
        range.render(rangeCtx)
        assertEquals("((t.n > ?) and (t.n <= ?))", rangeCtx.buildCommand().sql)
        assertEquals(listOf(1, 5), rangeCtx.buildCommand().parameters.map { it.value })

        val inCtx = org.babyfish.jimmer.sql.db.SqlRenderContext()
        n.inList(emptyList()).render(inCtx)
        assertEquals("1 = 0", inCtx.buildCommand().sql)
        val notInCtx = org.babyfish.jimmer.sql.db.SqlRenderContext()
        n.notInList(emptyList()).render(notInCtx)
        assertEquals("1 = 1", notInCtx.buildCommand().sql)
    }
}
