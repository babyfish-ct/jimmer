package org.babyfish.jimmer.sql.kt.ast.expression

import kotlin.test.Test
import kotlin.test.assertEquals
import org.babyfish.jimmer.sql.ast.SqlTimeUnit
import org.babyfish.jimmer.sql.ast.expr.ExpressionNode
import org.babyfish.jimmer.sql.compat.PlatformDate
import org.babyfish.jimmer.sql.db.SqlRenderContext

class NativeKDateExpressionsTest {

    private fun render(expr: KExpression<*>): String {
        val context = SqlRenderContext()
        when (expr) {
            is NativeNonNullKExpression<*> -> (expr.node as ExpressionNode<*>).render(context)
            is NativeNullableKExpression<*> -> (expr.node as ExpressionNode<*>).render(context)
            else -> error("Unexpected expression: $expr")
        }
        return context.buildCommand().sql
    }

    @Test
    fun testDatePlusMinusAndDiff() {
        val date = value(PlatformDate(1000))
        assertEquals(
            "dateadd(day, ?, ?)",
            render(date.plus(5, SqlTimeUnit.DAYS))
        )
        assertEquals(
            "dateadd(day, -(?), ?)",
            render(date.minus(value(5L), SqlTimeUnit.DAYS))
        )
        assertEquals(
            "(? - ?) * 1440",
            render(date.diff(PlatformDate(2000), SqlTimeUnit.MINUTES))
        )
        val nullable = date.asNullable()
        assertEquals(
            "dateadd(year, ? * 10, ?)",
            render(nullable.plus(2L, SqlTimeUnit.DECADES))
        )
        assertEquals(
            "(? - ?) / 365.24",
            render(nullable.diff(value(PlatformDate(2000)), SqlTimeUnit.YEARS))
        )
    }
}
