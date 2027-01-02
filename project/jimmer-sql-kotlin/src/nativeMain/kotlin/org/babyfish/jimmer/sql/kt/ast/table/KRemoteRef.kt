package org.babyfish.jimmer.sql.kt.ast.table

import org.babyfish.jimmer.sql.kt.ast.expression.KPropExpression
import org.babyfish.jimmer.sql.kt.ast.table.impl.KRemoteRefImplementor

interface KRemoteRef<E : Any> {

    interface NonNull<E : Any> : KRemoteRef<E>

    interface Nullable<E : Any> : KRemoteRef<E>

    companion object {
        fun <E : Any> protect(table: KNonNullTable<E>): NonNull<E> =
            NonNullImpl(table)

        fun <E : Any> protect(table: KNullableTable<E>): Nullable<E> =
            NullableImpl(table)
    }
}

private class NonNullImpl<E : Any>(
    private val table: KNonNullTable<E>
) : KRemoteRef.NonNull<E>, KRemoteRefImplementor<E> {
    @Suppress("UNCHECKED_CAST")
    override fun <X : Any> id(): KPropExpression<X> =
        table.getId<Any>() as KPropExpression<X>
}

private class NullableImpl<E : Any>(
    private val table: KNullableTable<E>
) : KRemoteRef.Nullable<E>, KRemoteRefImplementor<E> {
    @Suppress("UNCHECKED_CAST")
    override fun <X : Any> id(): KPropExpression<X> =
        table.getId<Any>() as KPropExpression<X>
}
