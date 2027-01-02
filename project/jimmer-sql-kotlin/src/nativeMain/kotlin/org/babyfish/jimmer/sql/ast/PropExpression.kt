package org.babyfish.jimmer.sql.ast

/**
 * Property-backed expression contract shared by mutation APIs on Native.
 */
interface PropExpression<T> : Expression<T> {

    interface Str : PropExpression<String>, StringExpression

    interface Num<N> : PropExpression<N>, NumericExpression<N>
        where N : Number, N : Comparable<N>

    interface Cmp<T : Comparable<*>> : PropExpression<T>, ComparableExpression<T>
}
