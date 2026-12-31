package org.babyfish.jimmer.sql.ast

import org.babyfish.jimmer.EmbeddableDto
import org.babyfish.jimmer.meta.ImmutableProp
import org.babyfish.jimmer.sql.ast.impl.CoalesceBuilder
import org.babyfish.jimmer.sql.ast.impl.ComparableExpressionImplementor
import org.babyfish.jimmer.sql.ast.impl.DateExpressionImplementor
import org.babyfish.jimmer.sql.ast.impl.NumericExpressionImplementor
import org.babyfish.jimmer.sql.ast.impl.StringExpressionImplementor
import org.babyfish.jimmer.sql.ast.impl.TemporalExpressionImplementor
import org.babyfish.jimmer.sql.fetcher.Fetcher
import java.time.temporal.Temporal
import java.util.Date

interface PropExpression<T> : Expression<T> {

    interface Str : Cmp<String>, StringExpressionImplementor

    interface Num<N> : Cmp<N>, NumericExpressionImplementor<N>
        where N : Number, N : Comparable<N>

    interface Dt<T> : Cmp<T>, DateExpressionImplementor<T>
        where T : Date, T : Comparable<Date>

    interface Tp<T> : Cmp<T>, TemporalExpressionImplementor<T>
        where T : Temporal, T : Comparable<*>

    interface Cmp<T : Comparable<*>> : PropExpression<T>, ComparableExpressionImplementor<T>

    interface Embedded<T> : PropExpression<T> {

        fun <XE : Expression<*>> get(prop: String): XE

        fun <XE : Expression<*>> get(prop: ImmutableProp): XE

        fun fetch(fetcher: Fetcher<T>): Selection<T>

        fun <D : EmbeddableDto<T & Any>> fetch(dtoType: Class<D>?): Selection<D>

        override fun coalesce(defaultValue: T): Expression<T> {
            throw UnsupportedOperationException("Embedded property does not support coalesce")
        }

        override fun coalesce(defaultExpr: Expression<T>): Expression<T> {
            throw UnsupportedOperationException("Embedded property does not support coalesce")
        }

        override fun coalesceBuilder(): CoalesceBuilder<T> {
            throw UnsupportedOperationException("Embedded property does not support coalesce")
        }
    }
}
