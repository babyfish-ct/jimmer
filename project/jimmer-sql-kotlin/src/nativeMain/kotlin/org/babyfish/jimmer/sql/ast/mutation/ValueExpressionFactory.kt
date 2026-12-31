package org.babyfish.jimmer.sql.ast.mutation

import org.babyfish.jimmer.meta.ImmutableProp
import org.babyfish.jimmer.meta.TypedProp
import org.babyfish.jimmer.sql.ast.ComparableExpression
import org.babyfish.jimmer.sql.ast.Expression
import org.babyfish.jimmer.sql.ast.NumericExpression
import org.babyfish.jimmer.sql.ast.StringExpression

/**
 * Creates scalar expressions for values supplied by the object being saved.
 * The physical SQL form can be a variable or a dialect-specific source column.
 */
interface ValueExpressionFactory<E> {

    fun <V> newValue(prop: TypedProp.Scalar<E, V>): Expression<V>

    fun newString(prop: TypedProp.Scalar<E, String>): StringExpression

    fun <N> newNumber(prop: TypedProp.Scalar<E, N>): NumericExpression<N>
        where N : Number, N : Comparable<N>

    fun <C : Comparable<*>> newComparable(prop: TypedProp.Scalar<E, C>): ComparableExpression<C>

    fun <V> newValue(prop: ImmutableProp): Expression<V>
}
