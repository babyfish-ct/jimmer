package org.babyfish.jimmer.sql.ast.impl.util
import kotlin.jvm.JvmField

import org.babyfish.jimmer.sql.ast.Expression
import org.babyfish.jimmer.sql.ast.NumericExpression

interface RowCounts {

    companion object {

        @JvmField
        val INSTANCE: NumericExpression<Long> = Expression.constant(1).count()
    }
}
