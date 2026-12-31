package org.babyfish.jimmer.sql.kt.ast.expression

import kotlin.test.Test
import kotlin.test.assertIs
import org.babyfish.jimmer.sql.ast.LikeMode
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import org.babyfish.jimmer.sql.ast.expr.ConstantExpression
import org.babyfish.jimmer.sql.ast.expr.ExpressionNode
import org.babyfish.jimmer.sql.kt.ast.query.KTypedSubQuery
import org.babyfish.jimmer.sql.db.SqlRenderContext

class NativeKExpressionTest {

    private fun render(expr: KExpression<*>): String {
        val context = SqlRenderContext()
        when (expr) {
            is NativeNonNullKExpression<*> -> (expr.node as ExpressionNode<*>).render(context)
            is NativeNullableKExpression<*> -> (expr.node as ExpressionNode<*>).render(context)
            else -> error("Unexpected expression implementation: $expr")
        }
        return context.buildCommand().sql
    }

    @Test
    fun `native KExpression arithmetic and predicates render through common nodes`() {
        val number = value(10) + 2
        assertEquals("(? + ?)", render(number))
        assertEquals("((? + ?) > ?)", render(number gt 5))

        val name = value("alpha")
        val predicate = (name like "a%") and (value("beta") notLike "b%")
        assertEquals("(? like ? and not (? like ?))", render(predicate))

        val inner = value("x")
        assertEquals("?", render(value<Any>(inner)))
        assertEquals("? is null", render(value("x").eq(null)))
        assertEquals("? is not null", render(value("x").isNotNull()))
        assertEquals("? is null", render(value("x").eq(nullValue<String>())))
        assertEquals("? is null", render(nullValue<String>().eq(value("x"))))
        assertEquals("? is not null", render(value("x").ne(nullValue<String>())))
        assertEquals("? is not null", render(nullValue<String>().ne(value("x"))))
        assertEquals("? in (?, ?)", render(value(1) `in` listOf(1, 2)))
        assertEquals("? in (?, ?)", render(value(1).valueIn(listOf(1, 2))))
        assertEquals("? not in (?, ?)", render(value(1).valueNotIn(listOf(1, 2))))
        assertEquals("? not in (?)", render(value(1) expressionNotIn listOf(value(2))))
        assertEquals("? in (?)", render(value(1) expressionIn listOf(value(2))))
        assertEquals("? in (?, ?)", render(value(1).nullableValueIn(listOf(1, null))))
        assertEquals("? not in (?, ?)", render(value(1).nullableValueNotIn(listOf(1, null))))
        val template: KNonNullExpression<Int> = sql("coalesce(?, ?)", value(1) + 2, value(3))
        assertEquals("coalesce((? + ?), ?)", render(template))
        val nullableTemplate: KNullableExpression<Int> = sqlNullable("coalesce(?, ?)", value(4) * 2, nullValue<Int>())
        assertEquals("coalesce((? * ?), null)", render(nullableTemplate))
        assertEquals("1 + 1", render(sql(Int::class, "1 + 1")))
        assertEquals("? + ?", render(sqlNullable(Int::class, "? + ?", value(1), value(2))))

        val dslTemplate: KNonNullExpression<Int> = sql("coalesce(%e, %v)") {
            expression(constant(1) + 2)
            value(3)
        }
        assertEquals("coalesce((1 + ?), ?)", render(dslTemplate))

        val quotedTemplate: KNonNullExpression<String> = sql("'%e' || %e") {
            expression(constant("x"))
        }
        assertEquals("'%e' || 'x'", render(quotedTemplate))

        val nullableDslTemplate: KNullableExpression<Int> = sqlNullable("coalesce(%e, %v)") {
            expression(constant(1))
            value(2)
        }
        assertEquals("coalesce(1, ?)", render(nullableDslTemplate))

        assertFailsWith<IllegalArgumentException> {
            sql<Int>("coalesce(%e, %v)") { }
        }
        assertFailsWith<IllegalArgumentException> {
            sql<Int>("1 + 1") { expression(constant(1)) }
        }
        assertFailsWith<IllegalArgumentException> {
            sql<Int>("1 + 1") { value(1) }
        }
    }

    @Test
    fun `native KExpression functions and logical composition work`() {
        val upper = value("abc").upper()
        assertEquals("upper(?)", render(upper))
        assertEquals("length(upper(?))", render(upper.length()))

        val combined = or(
            value(1) lt 2,
            and(value(3).isNotNull(), not(value(false)))
        )
        assertEquals("((? < ?) or (? is not null and not (false)))", render(combined!!))
    }
    @Test
    fun `native KExpression supports nullable composition and coalesce`() {
        val nullableNumber = nullValue<Int>()
        assertEquals("?", render(+value(1)))
        assertEquals("null", render(+nullValue<Int>()))
        assertEquals("null", render(nullValue(Int::class)))
        val sum = nullableNumber + 5
        assertEquals("(null + ?)", render(sum))
        assertEquals("-((null + ?))", render(-sum))

        val nullableString = nullValue<String>()
        assertEquals("upper(null)", render(nullableString.upper()))
        assertEquals("length(null)", render(nullableString.length()))
        assertEquals("null like ?", render(nullableString like "a%"))

        val fallback = nullableNumber.coalesce(0)
        assertEquals("coalesce(null, ?)", render(fallback))
        val builder = nullableNumber.coalesce().or(1).end()
        assertEquals("coalesce(null, ?)", render(builder))
        val nullableBuilder = nullableNumber.coalesce().or(nullValue<Int>()).or(2).end()
        assertEquals("coalesce(null, null, ?)", render(nullableBuilder))
    }

    @Test
    fun `native KExpression supports ranges and case insensitive like`() {
        val range = value(1).between(0, 5)
        assertEquals("((? >= ?) and (? <= ?))", render(range))
        assertEquals("not (((? >= ?) and (? <= ?)))", render(value(1).notBetween(0, 5)))
        assertEquals("((? >= ?) and (? <= ?))", render(value(1).between(value(0), value(5))))

        val text = value("Alpha")
        assertEquals("? ilike ?", render(text ilike "a%"))
        assertEquals("not (? ilike ?)", render(text.ilike("a%", LikeMode.ANYWHERE).not()))
        assertEquals("not (? like ?)", render(text.notLike("a%")))
        assertEquals("not (? like ?)", render(text.notLike("a%", LikeMode.START)))
        assertEquals("not (? ilike ?)", render(text.notIlike("a%")))
        assertEquals("not (? ilike ?)", render(text.notIlike(value("a%"), LikeMode.END)))
    }

    @Test
    fun `native KExpression supports conditional predicates and nullable conversion`() {
        val value = value("abc")
        assertEquals("(? = ?)", render(value eq "abc"))
        assertEquals(null, value.eqIf(null))
        assertEquals(null, value.eqIf(false, "abc"))
        assertEquals("(? = ?)", render(value.eqIf(true, "abc")!!))
        assertEquals("(? <> ?)", render(value.neIf("x")!!))
        assertEquals(null, value.eqIf(""))
        assertEquals(null, value.neIf(null))

        assertEquals("? in (?, ?)", render(value `in` listOf("a", "b")))
        assertEquals(null, value.inIf(null))
        assertEquals("? in (?)", render(value.inIf(true, listOf("a"))!!))
        assertEquals("? not in (?)", render(value.notInIf(true, listOf("a"))!!))
        assertEquals("? in (?)", render(value.nullableIn(listOf("a"))))
        assertEquals(null, value.nullableInIf(false, listOf("a")))

        assertEquals("? like ?", render(value.like("a%", LikeMode.ANYWHERE)))
        assertEquals(null, value.likeIf(null))
        assertEquals(null, value.likeIf("", LikeMode.ANYWHERE))
        assertEquals("? like ?", render(value.likeIf("a%", LikeMode.ANYWHERE)!!))
        assertEquals("? ilike ?", render(value.ilikeIf("a%", LikeMode.ANYWHERE)!!))

        val nullable = value.asNullable()
        assertIs<NativeNullableKExpression<*>>(nullable)
        assertIs<NativeNonNullKExpression<*>>(nullable.asNonNull())
    }

    @Test
    fun `native KExpression tuple functions render composite selections`() {
        val pair = tuple(value(1), value("a"))
        assertEquals("(?, ?)", render(pair))
        val triple = tuple(value(1), value(2), value(3))
        assertEquals("(?, ?, ?)", render(triple))
    }

    @Test
    fun `native KExpression case expressions render through common nodes`() {
        val searched = case()
            .match(value(1) gt 0, "positive")
            .otherwise("negative")
        assertEquals(
            "case when (? > ?) then ? else ? end",
            render(searched)
        )
        val simple = case(value(1))
            .match(1, "one")
            .match(2, "two")
            .otherwise("other")
        assertEquals(
            "case ? when ? then ? when ? then ? else ? end",
            render(simple)
        )
        val nullable = case(value(1))
            .match(1, value("x").asNullable())
            .otherwise()
        val context = SqlRenderContext()
        (nullable as NativeNullableKExpression<*>).node.render(context)
        assertEquals("case ? when ? then ? else null end", context.buildCommand().sql)
    }

    private class FakeNonNullSubQuery<T : Any>(
        node: ExpressionNode<T>
    ) : NativeNonNullKExpression<T>(node), KTypedSubQuery.NonNull<T> {
        override fun union(other: KTypedSubQuery<T>): KTypedSubQuery<T> = this
        override fun union(other: KTypedSubQuery.NonNull<T>): KTypedSubQuery.NonNull<T> = this
        override fun union(other: KTypedSubQuery.Nullable<T>): KTypedSubQuery.Nullable<T> =
            throw UnsupportedOperationException()
        override fun unionAll(other: KTypedSubQuery<T>): KTypedSubQuery<T> = this
        override fun unionAll(other: KTypedSubQuery.NonNull<T>): KTypedSubQuery.NonNull<T> = this
        override fun unionAll(other: KTypedSubQuery.Nullable<T>): KTypedSubQuery.Nullable<T> =
            throw UnsupportedOperationException()
        override fun minus(other: KTypedSubQuery<T>): KTypedSubQuery.NonNull<T> = this
        override fun intersect(other: KTypedSubQuery<T>): KTypedSubQuery.NonNull<T> = this
    }

    @Test
    fun `native KExpression subquery functions render through common nodes`() {
        val query = FakeNonNullSubQuery(ConstantExpression(1))
        assertEquals("all(?)", render(all(query)))
        assertEquals("any(?)", render(any(query)))
        assertEquals("exists(?)", render(exists(query)))
        assertEquals("not exists(?)", render(notExists(query)))
        assertEquals("? in (?)", render(value(2) valueIn query))
        assertEquals("? not in (?)", render(value(2) valueNotIn query))
    }

    @Test
    fun `native KExpression aggregate functions render through common nodes`() {
        val number = value(10)
        assertEquals("count(?)", render(count(number)))
        assertEquals("count(distinct ?)", render(count(number, true)))
        assertEquals("sum(?)", render(sum(number)))
        assertEquals("sum(?)", render(sumAsLong(number)))
        assertEquals("min(?)", render(min(number)))
        assertEquals("max(?)", render(max(number)))
        assertEquals("avg(?)", render(avg(number)))
    }

    @Test
    fun `native KExpression string functions use common FunctionExpression`() {
        val text = value("abc")
        assertEquals("ltrim(?)", render(text.ltrim()))
        assertEquals("rtrim(?)", render(text.rtrim()))
        assertEquals("lpad(?, ?, ?)", render(text.lpad(5, "0")))
        assertEquals("lpad(?, ?, ?)", render(text.lpad(value(5), "0")))
        assertEquals("rpad(?, ?, ?)", render(text.rpad(5, "0")))
        assertEquals("rpad(?, ?, ?)", render(text.rpad(value(5), "0")))
        assertEquals("left(?, ?)", render(text.left(2)))
        assertEquals("left(?, ?)", render(text.left(value(2))))
        assertEquals("right(?, ?)", render(text.right(2)))
        assertEquals("right(?, ?)", render(text.right(value(2))))
        assertEquals("substring(?, ?)", render(text.substring(1)))
        assertEquals("substring(?, ?, ?)", render(text.substring(1, 2)))
        assertEquals("substring(?, ?)", render(text.substring(value(1))))
        assertEquals("substring(?, ?, ?)", render(text.substring(value(1), value(2))))
        assertEquals("position(? in ?)", render(text.position("a")))
        assertEquals("position(? in ?, ?)", render(text.position("a", 2)))
        assertEquals("position(? in ?)", render(text.position(value("a"))))
        assertEquals("replace(?, ?, ?)", render(text.replace("a", "b")))
        assertEquals("reverse(?)", render(text.reverse()))
        val nullable = text.asNullable()
        assertEquals("replace(?, ?, ?)", render(nullable.replace("a", "b")))
        assertEquals("reverse(?)", render(nullable.reverse()))
    }

    @Test
    fun `native KExpression supports rowCount and order conversion`() {
        assertEquals("count(*)", render(rowCount()))
        val asc = value(1).asc()
        val ascContext = SqlRenderContext()
        asc.renderTo(ascContext)
        assertEquals("? asc", ascContext.buildCommand().sql)
        val desc = value(1).desc()
        val descContext = SqlRenderContext()
        desc.renderTo(descContext)
        assertEquals("? desc", descContext.buildCommand().sql)
    }

}
