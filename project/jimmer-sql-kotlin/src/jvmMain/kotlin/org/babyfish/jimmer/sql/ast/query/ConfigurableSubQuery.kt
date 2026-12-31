package org.babyfish.jimmer.sql.ast.query

import org.babyfish.jimmer.lang.NewChain
import org.babyfish.jimmer.sql.ast.*
import org.babyfish.jimmer.sql.ast.impl.*
import org.babyfish.jimmer.sql.ast.impl.query.MergedTypedSubQueryImpl
import java.time.temporal.Temporal
import java.util.Date

interface ConfigurableSubQuery<R> : TypedSubQuery<R> {

    @NewChain
    fun limit(limit: Int): ConfigurableSubQuery<R>

    @NewChain
    fun offset(offset: Long): ConfigurableSubQuery<R>

    @NewChain
    fun limit(limit: Int, offset: Long): ConfigurableSubQuery<R>

    @NewChain
    fun distinct(): ConfigurableSubQuery<R>

    /**
     * Set the hint
     * @param hint Optional hint, both **&#47;*+ sth *&#47;** and **sth** are OK.
     * @return A new query object
     */
    fun hint(hint: String?): ConfigurableSubQuery<R>

    interface Str : ConfigurableSubQuery<String>, StringExpressionImplementor {

        override fun union(other: TypedSubQuery<String>): TypedSubQuery.Str =
            MergedTypedSubQueryImpl.of("union", this, other) as TypedSubQuery.Str

        override fun unionAll(other: TypedSubQuery<String>): TypedSubQuery.Str =
            MergedTypedSubQueryImpl.of("union all", this, other) as TypedSubQuery.Str

        override fun minus(other: TypedSubQuery<String>): TypedSubQuery.Str =
            MergedTypedSubQueryImpl.of("minus", this, other) as TypedSubQuery.Str

        override fun intersect(other: TypedSubQuery<String>): TypedSubQuery.Str =
            MergedTypedSubQueryImpl.of("intersect", this, other) as TypedSubQuery.Str
    }

    interface Num<N> : ConfigurableSubQuery<N>, NumericExpressionImplementor<N>
        where N : Number, N : Comparable<N> {

        override fun union(other: TypedSubQuery<N>): TypedSubQuery.Num<N> =
            MergedTypedSubQueryImpl.of("union", this, other) as TypedSubQuery.Num<N>

        override fun unionAll(other: TypedSubQuery<N>): TypedSubQuery.Num<N> =
            MergedTypedSubQueryImpl.of("union all", this, other) as TypedSubQuery.Num<N>

        override fun minus(other: TypedSubQuery<N>): TypedSubQuery.Num<N> =
            MergedTypedSubQueryImpl.of("minus", this, other) as TypedSubQuery.Num<N>

        override fun intersect(other: TypedSubQuery<N>): TypedSubQuery.Num<N> =
            MergedTypedSubQueryImpl.of("intersect", this, other) as TypedSubQuery.Num<N>
    }

    interface Cmp<T : Comparable<*>> : ConfigurableSubQuery<T>, ComparableExpressionImplementor<T> {

        override fun union(other: TypedSubQuery<T>): TypedSubQuery.Cmp<T> =
            MergedTypedSubQueryImpl.of("union", this, other) as TypedSubQuery.Cmp<T>

        override fun unionAll(other: TypedSubQuery<T>): TypedSubQuery.Cmp<T> =
            MergedTypedSubQueryImpl.of("union all", this, other) as TypedSubQuery.Cmp<T>

        override fun minus(other: TypedSubQuery<T>): TypedSubQuery.Cmp<T> =
            MergedTypedSubQueryImpl.of("minus", this, other) as TypedSubQuery.Cmp<T>

        override fun intersect(other: TypedSubQuery<T>): TypedSubQuery.Cmp<T> =
            MergedTypedSubQueryImpl.of("intersect", this, other) as TypedSubQuery.Cmp<T>
    }

    interface Dt<T : Date> : ConfigurableSubQuery<T>, DateExpressionImplementor<T> {

        override fun union(other: TypedSubQuery<T>): TypedSubQuery.Dt<T> =
            MergedTypedSubQueryImpl.of("union", this, other) as TypedSubQuery.Dt<T>

        override fun unionAll(other: TypedSubQuery<T>): TypedSubQuery.Dt<T> =
            MergedTypedSubQueryImpl.of("union all", this, other) as TypedSubQuery.Dt<T>

        override fun minus(other: TypedSubQuery<T>): TypedSubQuery.Dt<T> =
            MergedTypedSubQueryImpl.of("minus", this, other) as TypedSubQuery.Dt<T>

        override fun intersect(other: TypedSubQuery<T>): TypedSubQuery.Dt<T> =
            MergedTypedSubQueryImpl.of("intersect", this, other) as TypedSubQuery.Dt<T>
    }

    interface Tp<T> : ConfigurableSubQuery<T>, TemporalExpressionImplementor<T>
        where T : Temporal, T : Comparable<*> {

        override fun union(other: TypedSubQuery<T>): TypedSubQuery.Tp<T> =
            MergedTypedSubQueryImpl.of("union", this, other) as TypedSubQuery.Tp<T>

        override fun unionAll(other: TypedSubQuery<T>): TypedSubQuery.Tp<T> =
            MergedTypedSubQueryImpl.of("union all", this, other) as TypedSubQuery.Tp<T>

        override fun minus(other: TypedSubQuery<T>): TypedSubQuery.Tp<T> =
            MergedTypedSubQueryImpl.of("minus", this, other) as TypedSubQuery.Tp<T>

        override fun intersect(other: TypedSubQuery<T>): TypedSubQuery.Tp<T> =
            MergedTypedSubQueryImpl.of("intersect", this, other) as TypedSubQuery.Tp<T>
    }
}
