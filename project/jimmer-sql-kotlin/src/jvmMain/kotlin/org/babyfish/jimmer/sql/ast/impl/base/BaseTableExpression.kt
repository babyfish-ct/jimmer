package org.babyfish.jimmer.sql.ast.impl.base

import org.babyfish.jimmer.sql.ast.impl.ComparableExpressionImplementor
import org.babyfish.jimmer.sql.ast.impl.DateExpressionImplementor
import org.babyfish.jimmer.sql.ast.impl.ExpressionImplementor
import org.babyfish.jimmer.sql.ast.impl.NumericExpressionImplementor
import org.babyfish.jimmer.sql.ast.impl.StringExpressionImplementor
import org.babyfish.jimmer.sql.ast.impl.TemporalExpressionImplementor
import org.babyfish.jimmer.sql.ast.impl.render.AbstractSqlBuilder
import java.time.temporal.Temporal
import java.util.Date
import java.util.Objects

open class BaseTableExpression<T>(
    raw: ExpressionImplementor<T>,
    baseTableOwner: BaseTableOwner
) : AbstractBaseTableExpression<T, ExpressionImplementor<T>>(unwrapExpression(raw), baseTableOwner) {

    protected override fun renderWithoutReplacement(builder: AbstractSqlBuilder<*>) {
        val simpleBuilder = builder.assertSimple()
        simpleBuilder.astContext.pushStatement(
            baseTableOwner.baseTable.query.mutableQuery
        )
        try {
            val renderContext = simpleBuilder.queryRenderContext!!
            val read: BaseQueryRead = Objects.requireNonNull(
                renderContext.getBaseQueryReadSupport().expression(baseTableOwner),
                "No base-query export selection is available for $baseTableOwner"
            )!!
            builder
                .sql(simpleBuilder.alias(read.realBaseTable))
                .sql(".c")
                .sql(read.index(0).toString())
        } finally {
            simpleBuilder.astContext.popStatement()
        }
    }

    open class Cmp<T : Comparable<*>>(
        raw: ExpressionImplementor<T>,
        baseTableOwner: BaseTableOwner
    ) : BaseTableExpression<T>(raw, baseTableOwner), ComparableExpressionImplementor<T>

    class Str(
        raw: ExpressionImplementor<String>,
        baseTableOwner: BaseTableOwner
    ) : Cmp<String>(raw, baseTableOwner), StringExpressionImplementor {

        override val type: Class<String>
            get() = String::class.java
    }

    class Num<N>(
        raw: ExpressionImplementor<N>,
        baseTableOwner: BaseTableOwner
    ) : Cmp<N>(raw, baseTableOwner), NumericExpressionImplementor<N>
        where N : Number, N : Comparable<N>

    class Dt<T : Date>(
        raw: ExpressionImplementor<T>,
        baseTableOwner: BaseTableOwner
    ) : Cmp<T>(raw, baseTableOwner), DateExpressionImplementor<T>

    class Tp<T>(
        raw: ExpressionImplementor<T>,
        baseTableOwner: BaseTableOwner
    ) : Cmp<T>(raw, baseTableOwner), TemporalExpressionImplementor<T>
        where T : Temporal, T : Comparable<*>
}

@Suppress("UNCHECKED_CAST")
private fun <T> unwrapExpression(raw: ExpressionImplementor<T>): ExpressionImplementor<T> {
    if (raw is BaseTableExpression<*>) {
        return (raw as BaseTableExpression<T>).raw()
    }
    return raw
}
