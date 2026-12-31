package org.babyfish.jimmer.sql.ast.impl

import org.babyfish.jimmer.meta.ImmutableProp
import org.babyfish.jimmer.meta.TypedProp
import org.babyfish.jimmer.sql.ast.ComparableExpression
import org.babyfish.jimmer.sql.ast.Expression
import org.babyfish.jimmer.sql.ast.NumericExpression
import org.babyfish.jimmer.sql.ast.StringExpression
import org.babyfish.jimmer.sql.ast.mutation.ValueExpressionFactory

class ValueExpressionFactories<E> private constructor() : ValueExpressionFactory<E> {

    @Suppress("UNCHECKED_CAST")
    override fun <V> newValue(prop: TypedProp.Scalar<E, V>): Expression<V> =
        newValue(prop.unwrap())

    override fun newString(prop: TypedProp.Scalar<E, String>): StringExpression =
        SaveInputValueExpression.Str(prop.unwrap())

    override fun <N> newNumber(prop: TypedProp.Scalar<E, N>): NumericExpression<N>
        where N : Number, N : Comparable<N> =
        SaveInputValueExpression.Num<N>(prop.unwrap())

    override fun <C> newComparable(prop: TypedProp.Scalar<E, C>): ComparableExpression<C>
        where C : Comparable<*> =
        SaveInputValueExpression.Cmp<C>(prop.unwrap())

    @Suppress("UNCHECKED_CAST")
    override fun <V> newValue(prop: ImmutableProp): Expression<V> {
        val returnType = prop.returnClass
        if (returnType == String::class.java) {
            return SaveInputValueExpression.Str(prop) as Expression<V>
        }
        if (Number::class.java.isAssignableFrom(returnType)) {
            return SaveInputValueExpression.Num<Int>(prop) as Expression<V>
        }
        if (Comparable::class.java.isAssignableFrom(returnType)) {
            return SaveInputValueExpression.Cmp<String>(prop) as Expression<V>
        }
        return SaveInputValueExpression(prop)
    }

    companion object {

        private val FACTORY: ValueExpressionFactories<Any> = ValueExpressionFactories()

        @Suppress("UNCHECKED_CAST")
        @JvmStatic
        fun <E> of(): ValueExpressionFactory<E> =
            FACTORY as ValueExpressionFactory<E>
    }
}
