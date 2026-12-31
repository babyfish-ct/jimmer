package org.babyfish.jimmer.sql.ast

import org.babyfish.jimmer.sql.compat.PlatformDate
import org.babyfish.jimmer.sql.compat.PlatformTemporal

interface NativeContext {
    fun expression(expression: Expression<*>): NativeContext
    fun value(value: Any): NativeContext
}

interface NativeBuilder<T> : NativeContext {
    override fun expression(expression: Expression<*>): NativeBuilder<T>
    override fun value(value: Any): NativeBuilder<T>
    fun build(): Expression<T>

    interface Str : NativeBuilder<String> {
        override fun expression(expression: Expression<*>): Str
        override fun value(value: Any): Str
        override fun build(): StringExpression
    }

    interface Cmp<T : Comparable<*>> : NativeBuilder<T> {
        override fun expression(expression: Expression<*>): Cmp<T>
        override fun value(value: Any): Cmp<T>
        override fun build(): ComparableExpression<T>
    }

    interface Num<N> : Cmp<N>
        where N : Number, N : Comparable<N> {
        override fun expression(expression: Expression<*>): Num<N>
        override fun value(value: Any): Num<N>
        override fun build(): NumericExpression<N>
    }

    interface Dt<T> : Cmp<T>
        where T : PlatformDate, T : Comparable<PlatformDate> {
        override fun expression(expression: Expression<*>): Dt<T>
        override fun value(value: Any): Dt<T>
        override fun build(): DateExpression<T>
    }

    interface Tp<T> : Cmp<T>
        where T : PlatformTemporal, T : Comparable<T> {
        override fun expression(expression: Expression<*>): Tp<T>
        override fun value(value: Any): Tp<T>
        override fun build(): TemporalExpression<T>
    }

    interface Prd : NativeBuilder<Boolean> {
        override fun expression(expression: Expression<*>): Prd
        override fun value(value: Any): Prd
        override fun build(): Predicate
    }
}
