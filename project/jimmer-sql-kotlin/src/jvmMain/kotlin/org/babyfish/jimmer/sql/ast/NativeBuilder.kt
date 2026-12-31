package org.babyfish.jimmer.sql.ast

import org.babyfish.jimmer.lang.OldChain
import java.time.temporal.Temporal
import java.util.Date

interface NativeBuilder<T> : NativeContext {

    @OldChain
    override fun expression(expression: Expression<*>): NativeBuilder<T>

    @OldChain
    override fun value(value: Any): NativeBuilder<T>

    fun build(): Expression<T>

    interface Str : NativeBuilder<String> {

        @OldChain
        override fun expression(expression: Expression<*>): NativeBuilder<String>

        @OldChain
        override fun value(value: Any): NativeBuilder<String>

        override fun build(): StringExpression
    }

    interface Cmp<T : Comparable<*>> : NativeBuilder<T> {

        @OldChain
        override fun expression(expression: Expression<*>): Cmp<T>

        @OldChain
        override fun value(value: Any): Cmp<T>

        override fun build(): ComparableExpression<T>
    }

    interface Num<N> : Cmp<N>
        where N : Number, N : Comparable<N> {

        @OldChain
        override fun expression(expression: Expression<*>): Num<N>

        override fun value(value: Any): Num<N>

        override fun build(): NumericExpression<N>
    }

    interface Dt<T> : Cmp<T>
        where T : Date, T : Comparable<Date> {

        @OldChain
        override fun expression(expression: Expression<*>): Dt<T>

        override fun value(value: Any): Dt<T>

        override fun build(): DateExpression<T>
    }

    interface Tp<T> : Cmp<T>
        where T : Temporal, T : Comparable<*> {

        @OldChain
        override fun expression(expression: Expression<*>): Tp<T>

        override fun value(value: Any): Tp<T>

        override fun build(): TemporalExpression<T>
    }

    interface Prd : NativeBuilder<Boolean> {

        @OldChain
        override fun expression(expression: Expression<*>): Prd

        @OldChain
        override fun value(value: Any): Prd

        override fun build(): Predicate
    }
}
