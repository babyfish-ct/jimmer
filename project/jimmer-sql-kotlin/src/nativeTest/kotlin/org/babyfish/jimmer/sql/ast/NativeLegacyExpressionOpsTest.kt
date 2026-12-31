package org.babyfish.jimmer.sql.ast

import kotlin.test.Test
import kotlin.test.assertEquals
import org.babyfish.jimmer.sql.ast.query.Order
import org.babyfish.jimmer.sql.ast.query.OrderMode
import org.babyfish.jimmer.meta.NullOrderMode
import org.babyfish.jimmer.sql.db.SqlRenderContext
import org.babyfish.jimmer.sql.compat.PlatformDate
import org.babyfish.jimmer.sql.compat.platformClassOf
import org.babyfish.jimmer.sql.ast.impl.NativeBuilderImpl

class NativeLegacyExpressionOpsTest {

    private fun render(node: Expression<*>): Pair<String, List<Any?>> {
        val context = SqlRenderContext()
        node.renderTo(context)
        val command = context.buildCommand()
        return command.sql to command.parameters.map { it.value }
    }

    @Test
    fun testNumericOperationsAndOrder() {
        val base = Expression.value(10)
        val computed = base.plus(2).minus(1).times(3).div(2).rem(5)
        val rendered = render(computed)
        assertEquals("(((((? + ?) - ?) * ?) / ?) % ?)", rendered.first)
        assertEquals(listOf(10, 2, 1, 3, 2, 5), rendered.second)

        val negated = Expression.value(10).unaryMinus()
        assertEquals("-(?)", render(negated).first)

        val predicate = computed.gt(1).and(base.le(10).not())
        assertEquals("? is null", render(Expression.value("x").eq(Expression.nullValue<String>())).first)
        assertEquals("? is null", render(Expression.nullValue<String>().eq(Expression.value("x"))).first)
        assertEquals("? is not null", render(Expression.value("x").ne(Expression.nullValue<String>())).first)
        val p = render(predicate)
        assertEquals("(((((((? + ?) - ?) * ?) / ?) % ?) > ?) and not ((? <= ?)))", p.first)
        assertEquals(listOf(10, 2, 1, 3, 2, 5, 1, 10, 10), p.second)
        assertEquals("sum(?)", render(base.sum()).first)
        assertEquals("sum(?)", render(base.sumAsLong()).first)
        assertEquals("min(?)", render(base.min()).first)
        assertEquals("max(?)", render(base.max()).first)
        assertEquals("avg(?)", render(base.avg()).first)
        assertEquals("coalesce(?, ?)", render(base.coalesce(0)).first)
        assertEquals("coalesce(?, ?)", render(base.coalesce(Expression.value(0))).first)
        assertEquals("coalesce(?, ?)", render(base.coalesceBuilder().or(2).build()).first)
    }

    @Test
    fun testStringOperationsAndOrders() {
        val text = Expression.value("abc")
        assertEquals("(? + ?)", render(text.plus("def")).first)
        assertEquals("not (? like ?)", render(text.notLike("x%")).first)
        assertEquals("lower(?)", render(text.lower()).first)
        assertEquals("upper(?)", render(text.upper()).first)
        assertEquals("trim(?)", render(text.trim()).first)
        assertEquals("length(?)", render(text.length()).first)
        assertEquals("ltrim(?)", render(text.ltrim()).first)
        assertEquals("rtrim(?)", render(text.rtrim()).first)
        assertEquals("lower(trim(?))", render(text.trim().lower()).first)
        assertEquals("replace(?, 'a', 'b')", render(text.replace("a", "b")).first)
        assertEquals("replace(?, 'a', '''')", render(text.replace("a", "'")).first)
        assertEquals("reverse(?)", render(text.reverse()).first)
        assertEquals("lpad(?, ?, ?)", render(text.lpad(5, "0")).first)
        assertEquals("rpad(?, ?, ?)", render(text.rpad(Expression.value(5), "0")).first)
        assertEquals("left(?, ?)", render(text.left(2)).first)
        assertEquals("right(?, ?)", render(text.right(Expression.value(2))).first)
        assertEquals("concat(?, ?)", render(text.concat("x")).first)
        assertEquals("substring(?, ?, ?)", render(text.substring(1, 2)).first)
        assertEquals("substring(?, ?)", render(text.substring(Expression.value(1))).first)
        assertEquals("position(? in ?)", render(text.position("a")).first)
        assertEquals("position(? in ?, ?)", render(text.position("a", 2)).first)
        assertEquals("position(? in ?, ?)", render(text.position("a", Expression.value(2))).first)
        assertEquals("coalesce(?, ?)", render(text.coalesce("fallback")).first)
        assertEquals("coalesce(?, ?)", render(text.coalesce(Expression.value("fallback"))).first)
        assertEquals("coalesce(?, ?)", render(text.coalesceBuilder().or("x").build()).first)
        assertEquals(
            "coalesce(?, ?, ?)",
            render(text.coalesceBuilder().or(Expression.value("a")).or("b").build()).first
        )
        assertEquals("? like ?", render(text.like("a%")).first)
        assertEquals("? ilike ?", render(text.ilike("a%")).first)
        assertEquals(null, text.likeIf(false, "a%"))
        assertEquals(null, text.ilikeIf(""))
        assertEquals("? like ?", render(text.likeIf("a%")!!).first)

        val context = SqlRenderContext()
        Order(text, OrderMode.DESC, NullOrderMode.UNSPECIFIED).renderTo(context)
        assertEquals("? desc", context.buildCommand().sql)
        val nullsFirst = SqlRenderContext()
        Order(text, OrderMode.ASC, NullOrderMode.UNSPECIFIED).nullsFirst().renderTo(nullsFirst)
        assertEquals("? asc nulls first", nullsFirst.buildCommand().sql)
        val nullsLast = SqlRenderContext()
        Order(text, OrderMode.DESC, NullOrderMode.UNSPECIFIED).nullsLast().renderTo(nullsLast)
        assertEquals("? desc nulls last", nullsLast.buildCommand().sql)
    }
    @Test
    fun testRowCountsConstant() {
        val context = SqlRenderContext()
        org.babyfish.jimmer.sql.ast.impl.util.RowCounts.INSTANCE.renderTo(context)
        assertEquals("count(?)", context.buildCommand().sql)
        assertEquals(listOf(1), context.buildCommand().parameters.map { it.value })
    }

    @Test
    fun testDateExpression() {
        val date = Expression.value(PlatformDate(0L))
        assertEquals("dateadd(day, ?, ?)", render(date.plus(5, SqlTimeUnit.DAYS)).first)
        assertEquals("dateadd(day, -(?), ?)", render(date.minus(Expression.value(5L), SqlTimeUnit.DAYS)).first)
        assertEquals("(? - ?) * 1440", render(date.diff(Expression.value(PlatformDate(10L)), SqlTimeUnit.MINUTES)).first)
        assertEquals("coalesce(?, ?)", render(date.coalesceBuilder().or(PlatformDate(100L)).build()).first)
    }

    @Test
    fun testTupleExpressionFactory() {
        assertEquals(
            "? + ?",
            render(Expression.numeric().sql(Int::class, "? + ?", Expression.value(1), Expression.value(2))).first
        )
        assertEquals(
            "lower(?)",
            render(Expression.string().sql("lower(?)", Expression.value("abc"))).first
        )
        assertEquals(
            "lower(?)",
            render(
                Expression.string().sqlBuilder("lower(%e)").apply {
                    expression(Expression.value("abc"))
                }.build()
            ).first
        )
        assertEquals(
            "lower(?)",
            render(
                NativeBuilderImpl.any<String>(platformClassOf(String::class), "lower(%e)").apply {
                    expression(Expression.value("abc"))
                }.build()
            ).first
        )
        assertEquals(
            "? + ?",
            render(
                Expression.numeric().sqlBuilder(Int::class, "%e + %v").apply {
                    expression(Expression.value(1))
                    value(2)
                }.build()
            ).first
        )
        val tuple = Expression.tuple(Expression.value(1), Expression.value("a"))
        val rendered = render(tuple)
        assertEquals("(?, ?)", rendered.first)
        assertEquals(listOf(1, "a"), rendered.second)

        val tuple4 = Expression.tuple(
            Expression.value(1),
            Expression.value(2),
            Expression.value(3),
            Expression.value(4)
        )
        assertEquals("(?, ?, ?, ?)", render(tuple4).first)
    }

    @Test
    fun testComparableDefaults() {
        val number = Expression.value(5)
        assertEquals("((? >= ?) and (? <= ?))", render(number.between(1, 10)).first)
        assertEquals("((? >= ?) and (? <= ?))", render(number.between(Expression.value(1), Expression.value(10))).first)
        assertEquals("? not between ? and ?", render(number.notBetween(1, 10)).first)
        assertEquals("? not between ? and ?", render(number.notBetween(Expression.value(1), Expression.value(10))).first)
        assertEquals(null, number.notBetweenIf(false, 1, 10))
        assertEquals("(? > ?)", render(number.notBetweenIf(null, 10)!!).first)
        assertEquals("(? < ?)", render(number.notBetweenIf(1, null)!!).first)
        assertEquals(listOf(5, 1, 5, 10), render(number.between(1, 10)).second)
        assertEquals(null, number.ltIf(false, 3))
        assertEquals(true, render(number.ltIf(3)!!).first.contains("<"))
        assertEquals(true, render(number.leIf(3)!!).first.contains("<="))
        assertEquals(true, render(number.gtIf(3)!!).first.contains(">"))
        assertEquals(true, render(number.geIf(3)!!).first.contains(">="))
        assertEquals(null, number.geIf(null))
        assertEquals(null, number.betweenIf(false, 1, 10))
        assertEquals("? in (?, ?)", render(number.nullableIn(listOf(1, 2))).first)
        assertEquals("? not in (?, ?)", render(number.nullableNotIn(listOf(1, 2))).first)
        assertEquals(null, number.nullableInIf(false, listOf(1)))
        assertEquals(null, number.nullableNotInIf(null))
        assertEquals("? in (?, ?)", render(number.expressionIn(listOf(Expression.value(1), Expression.value(2)))).first)
        assertEquals("? not in (?)", render(number.expressionNotIn(listOf(Expression.value(1)))).first)
    }

}
