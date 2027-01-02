package org.babyfish.jimmer.sql.ast.query

import org.babyfish.jimmer.sql.ast.*
import org.babyfish.jimmer.sql.ast.impl.*
import org.babyfish.jimmer.sql.ast.impl.query.MergedTypedSubQueryImpl
import java.time.temporal.Temporal
import java.util.Date

interface TypedSubQuery<R> : ExpressionImplementor<R> {

    fun all(): Expression<R>

    fun any(): Expression<R>

    fun exists(): Predicate

    fun notExists(): Predicate

    /**
     * @deprecated Please use the static method `union(TypedSubQuery[])`
     */
    @Deprecated("Please use the static method union(TypedSubQuery[])")
    fun union(other: TypedSubQuery<R>): TypedSubQuery<R> =
        TypedSubQuery.union(this, other)

    /**
     * @deprecated Please use the static method `unionAll(TypedSubQuery[])`
     */
    @Deprecated("Please use the static method unionAll(TypedSubQuery[])")
    fun unionAll(other: TypedSubQuery<R>): TypedSubQuery<R> =
        TypedSubQuery.unionAll(this, other)

    /**
     * @deprecated Please use the static method `minus(TypedSubQuery[])`
     */
    @Deprecated("Please use the static method minus(TypedSubQuery[])")
    fun minus(other: TypedSubQuery<R>): TypedSubQuery<R> =
        TypedSubQuery.minus(this, other)

    /**
     * @deprecated Please use the static method `intersect(TypedSubQuery[])`
     */
    @Deprecated("Please use the static method intersect(TypedSubQuery[])")
    fun intersect(other: TypedSubQuery<R>): TypedSubQuery<R> =
        TypedSubQuery.intersect(this, other)

    companion object {

        @JvmStatic
        @SafeVarargs
        fun <R> union(vararg queries: TypedSubQuery<R>): TypedSubQuery<R> =
            MergedTypedSubQueryImpl.of("union", *queries)

        @JvmStatic
        @SafeVarargs
        fun <R> unionAll(vararg queries: TypedSubQuery<R>): TypedSubQuery<R> =
            MergedTypedSubQueryImpl.of("union all", *queries)

        @JvmStatic
        @SafeVarargs
        fun <R> minus(vararg queries: TypedSubQuery<R>): TypedSubQuery<R> =
            MergedTypedSubQueryImpl.of("minus", *queries)

        @JvmStatic
        @SafeVarargs
        fun <R> intersect(vararg queries: TypedSubQuery<R>): TypedSubQuery<R> =
            MergedTypedSubQueryImpl.of("intersect", *queries)
    }

    interface Str : TypedSubQuery<String>, StringExpressionImplementor {

        /**
         * @deprecated Please use the static method `intersect(TypedSubQuery[])`
         */
        @Deprecated("Please use the static method intersect(TypedSubQuery[])")
        override fun union(other: TypedSubQuery<String>): Str =
            MergedTypedSubQueryImpl.of("union", this, other) as Str

        /**
         * @deprecated Please use the static method `intersect(TypedSubQuery[])`
         */
        @Deprecated("Please use the static method intersect(TypedSubQuery[])")
        override fun unionAll(other: TypedSubQuery<String>): Str =
            MergedTypedSubQueryImpl.of("union all", this, other) as Str

        /**
         * @deprecated Please use the static method `intersect(TypedSubQuery[])`
         */
        @Deprecated("Please use the static method intersect(TypedSubQuery[])")
        override fun minus(other: TypedSubQuery<String>): Str =
            MergedTypedSubQueryImpl.of("minus", this, other) as Str

        /**
         * @deprecated Please use the static method `intersect(TypedSubQuery[])`
         */
        @Deprecated("Please use the static method intersect(TypedSubQuery[])")
        override fun intersect(other: TypedSubQuery<String>): Str =
            MergedTypedSubQueryImpl.of("intersect", this, other) as Str

        companion object {

            @JvmStatic
            @SafeVarargs
            fun union(vararg queries: TypedSubQuery<String>): Str =
                MergedTypedSubQueryImpl.of("union", *queries) as Str

            @JvmStatic
            @SafeVarargs
            fun unionAll(vararg queries: TypedSubQuery<String>): Str =
                MergedTypedSubQueryImpl.of("union all", *queries) as Str

            @JvmStatic
            @SafeVarargs
            fun minus(vararg queries: TypedSubQuery<String>): Str =
                MergedTypedSubQueryImpl.of("minus", *queries) as Str

            @JvmStatic
            @SafeVarargs
            fun intersect(vararg queries: TypedSubQuery<String>): Str =
                MergedTypedSubQueryImpl.of("intersect", *queries) as Str
        }
    }

    interface Num<N> : TypedSubQuery<N>, NumericExpressionImplementor<N>
        where N : Number, N : Comparable<N> {

        /**
         * @deprecated Please use the static method `intersect(TypedSubQuery[])`
         */
        @Deprecated("Please use the static method intersect(TypedSubQuery[])")
        override fun union(other: TypedSubQuery<N>): Num<N> =
            MergedTypedSubQueryImpl.of("union", this, other) as Num<N>

        /**
         * @deprecated Please use the static method `intersect(TypedSubQuery[])`
         */
        @Deprecated("Please use the static method intersect(TypedSubQuery[])")
        override fun unionAll(other: TypedSubQuery<N>): Num<N> =
            MergedTypedSubQueryImpl.of("union all", this, other) as Num<N>

        /**
         * @deprecated Please use the static method `intersect(TypedSubQuery[])`
         */
        @Deprecated("Please use the static method intersect(TypedSubQuery[])")
        override fun minus(other: TypedSubQuery<N>): Num<N> =
            MergedTypedSubQueryImpl.of("minus", this, other) as Num<N>

        /**
         * @deprecated Please use the static method `intersect(TypedSubQuery[])`
         */
        @Deprecated("Please use the static method intersect(TypedSubQuery[])")
        override fun intersect(other: TypedSubQuery<N>): Num<N> =
            MergedTypedSubQueryImpl.of("intersect", this, other) as Num<N>

        companion object {

            @JvmStatic
            @SafeVarargs
            fun <N> union(vararg queries: TypedSubQuery<N>): Num<N>
                where N : Number, N : Comparable<N> =
                MergedTypedSubQueryImpl.of("union", *queries) as Num<N>

            @JvmStatic
            @SafeVarargs
            fun <N> unionAll(vararg queries: TypedSubQuery<N>): Num<N>
                where N : Number, N : Comparable<N> =
                MergedTypedSubQueryImpl.of("union all", *queries) as Num<N>

            @JvmStatic
            @SafeVarargs
            fun <N> minus(vararg queries: TypedSubQuery<N>): Num<N>
                where N : Number, N : Comparable<N> =
                MergedTypedSubQueryImpl.of("minus", *queries) as Num<N>

            @JvmStatic
            @SafeVarargs
            fun <N> intersect(vararg queries: TypedSubQuery<N>): Num<N>
                where N : Number, N : Comparable<N> =
                MergedTypedSubQueryImpl.of("intersect", *queries) as Num<N>
        }
    }

    interface Cmp<T : Comparable<*>> : TypedSubQuery<T>, ComparableExpressionImplementor<T> {

        /**
         * @deprecated Please use the static method `intersect(TypedSubQuery[])`
         */
        @Deprecated("Please use the static method intersect(TypedSubQuery[])")
        override fun union(other: TypedSubQuery<T>): Cmp<T> =
            MergedTypedSubQueryImpl.of("union", this, other) as Cmp<T>

        /**
         * @deprecated Please use the static method `intersect(TypedSubQuery[])`
         */
        @Deprecated("Please use the static method intersect(TypedSubQuery[])")
        override fun unionAll(other: TypedSubQuery<T>): Cmp<T> =
            MergedTypedSubQueryImpl.of("union all", this, other) as Cmp<T>

        /**
         * @deprecated Please use the static method `intersect(TypedSubQuery[])`
         */
        @Deprecated("Please use the static method intersect(TypedSubQuery[])")
        override fun minus(other: TypedSubQuery<T>): Cmp<T> =
            MergedTypedSubQueryImpl.of("minus", this, other) as Cmp<T>

        /**
         * @deprecated Please use the static method `intersect(TypedSubQuery[])`
         */
        @Deprecated("Please use the static method intersect(TypedSubQuery[])")
        override fun intersect(other: TypedSubQuery<T>): Cmp<T> =
            MergedTypedSubQueryImpl.of("intersect", this, other) as Cmp<T>

        companion object {

            @JvmStatic
            @SafeVarargs
            fun <T : Comparable<*>> union(vararg queries: TypedSubQuery<T>): Cmp<T> =
                MergedTypedSubQueryImpl.of("union", *queries) as Cmp<T>

            @JvmStatic
            @SafeVarargs
            fun <T : Comparable<*>> unionAll(vararg queries: TypedSubQuery<T>): Cmp<T> =
                MergedTypedSubQueryImpl.of("union all", *queries) as Cmp<T>

            @JvmStatic
            @SafeVarargs
            fun <T : Comparable<*>> minus(vararg queries: TypedSubQuery<T>): Cmp<T> =
                MergedTypedSubQueryImpl.of("minus", *queries) as Cmp<T>

            @JvmStatic
            @SafeVarargs
            fun <T : Comparable<*>> intersect(vararg queries: TypedSubQuery<T>): Cmp<T> =
                MergedTypedSubQueryImpl.of("intersect", *queries) as Cmp<T>
        }
    }

    interface Dt<T : Date> : TypedSubQuery<T>, DateExpressionImplementor<T> {

        /**
         * @deprecated Please use the static method `intersect(TypedSubQuery[])`
         */
        @Deprecated("Please use the static method intersect(TypedSubQuery[])")
        override fun union(other: TypedSubQuery<T>): Dt<T> =
            MergedTypedSubQueryImpl.of("union", this, other) as Dt<T>

        /**
         * @deprecated Please use the static method `intersect(TypedSubQuery[])`
         */
        @Deprecated("Please use the static method intersect(TypedSubQuery[])")
        override fun unionAll(other: TypedSubQuery<T>): Dt<T> =
            MergedTypedSubQueryImpl.of("union all", this, other) as Dt<T>

        /**
         * @deprecated Please use the static method `intersect(TypedSubQuery[])`
         */
        @Deprecated("Please use the static method intersect(TypedSubQuery[])")
        override fun minus(other: TypedSubQuery<T>): Dt<T> =
            MergedTypedSubQueryImpl.of("minus", this, other) as Dt<T>

        /**
         * @deprecated Please use the static method `intersect(TypedSubQuery[])`
         */
        @Deprecated("Please use the static method intersect(TypedSubQuery[])")
        override fun intersect(other: TypedSubQuery<T>): Dt<T> =
            MergedTypedSubQueryImpl.of("intersect", this, other) as Dt<T>

        companion object {

            @JvmStatic
            @SafeVarargs
            fun <T : Date> union(vararg queries: TypedSubQuery<T>): Dt<T> =
                MergedTypedSubQueryImpl.of("union", *queries) as Dt<T>

            @JvmStatic
            @SafeVarargs
            fun <T : Date> unionAll(vararg queries: TypedSubQuery<T>): Dt<T> =
                MergedTypedSubQueryImpl.of("union all", *queries) as Dt<T>

            @JvmStatic
            @SafeVarargs
            fun <T : Date> minus(vararg queries: TypedSubQuery<T>): Dt<T> =
                MergedTypedSubQueryImpl.of("minus", *queries) as Dt<T>

            @JvmStatic
            @SafeVarargs
            fun <T : Date> intersect(vararg queries: TypedSubQuery<T>): Dt<T> =
                MergedTypedSubQueryImpl.of("intersect", *queries) as Dt<T>
        }
    }

    interface Tp<T> : TypedSubQuery<T>, TemporalExpressionImplementor<T>
        where T : Temporal, T : Comparable<*> {

        /**
         * @deprecated Please use the static method `intersect(TypedSubQuery[])`
         */
        @Deprecated("Please use the static method intersect(TypedSubQuery[])")
        override fun union(other: TypedSubQuery<T>): Tp<T> =
            MergedTypedSubQueryImpl.of("union", this, other) as Tp<T>

        /**
         * @deprecated Please use the static method `intersect(TypedSubQuery[])`
         */
        @Deprecated("Please use the static method intersect(TypedSubQuery[])")
        override fun unionAll(other: TypedSubQuery<T>): Tp<T> =
            MergedTypedSubQueryImpl.of("union all", this, other) as Tp<T>

        /**
         * @deprecated Please use the static method `intersect(TypedSubQuery[])`
         */
        @Deprecated("Please use the static method intersect(TypedSubQuery[])")
        override fun minus(other: TypedSubQuery<T>): Tp<T> =
            MergedTypedSubQueryImpl.of("minus", this, other) as Tp<T>

        /**
         * @deprecated Please use the static method `intersect(TypedSubQuery[])`
         */
        @Deprecated("Please use the static method intersect(TypedSubQuery[])")
        override fun intersect(other: TypedSubQuery<T>): Tp<T> =
            MergedTypedSubQueryImpl.of("intersect", this, other) as Tp<T>

        companion object {

            @JvmStatic
            @SafeVarargs
            fun <T> union(vararg queries: TypedSubQuery<T>): Tp<T>
                where T : Temporal, T : Comparable<*> =
                MergedTypedSubQueryImpl.of("union", *queries) as Tp<T>

            @JvmStatic
            @SafeVarargs
            fun <T> unionAll(vararg queries: TypedSubQuery<T>): Tp<T>
                where T : Temporal, T : Comparable<*> =
                MergedTypedSubQueryImpl.of("union all", *queries) as Tp<T>

            @JvmStatic
            @SafeVarargs
            fun <T> minus(vararg queries: TypedSubQuery<T>): Tp<T>
                where T : Temporal, T : Comparable<*> =
                MergedTypedSubQueryImpl.of("minus", *queries) as Tp<T>

            @JvmStatic
            @SafeVarargs
            fun <T> intersect(vararg queries: TypedSubQuery<T>): Tp<T>
                where T : Temporal, T : Comparable<*> =
                MergedTypedSubQueryImpl.of("intersect", *queries) as Tp<T>
        }
    }
}
