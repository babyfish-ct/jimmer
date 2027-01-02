package org.babyfish.jimmer.sql.ast.table

import org.babyfish.jimmer.sql.ImmutableProps
import org.babyfish.jimmer.sql.association.Association
import org.babyfish.jimmer.sql.association.meta.AssociationType
import org.babyfish.jimmer.sql.ast.PropExpression
import org.babyfish.jimmer.sql.ast.impl.table.AssociationTableProxyImpl
import java.util.function.Function

interface AssociationTable<
    SE : Any,
    ST : Table<SE>,
    TE : Any,
    TT : Table<TE>
> : TableEx<Association<SE, TE>> {

    fun source(): ST = join<ST>("source")

    fun <SID> sourceId(): PropExpression<SID> =
        getAssociatedId<SID>("source")

    fun <TID> targetId(): PropExpression<TID> =
        getAssociatedId<TID>("target")

    fun target(): TT = join<TT>("target")

    companion object {

        @JvmStatic
        fun <
            SE : Any,
            ST : Table<SE>,
            TE : Any,
            TT : Table<TE>
        > of(sourceTableType: Class<ST>, targetTableGetter: Function<ST, TT>): AssociationTable<SE, ST, TE, TT> =
            AssociationTableProxyImpl.table<SE, ST, TE, TT>(
                AssociationType.of(
                    ImmutableProps.join(sourceTableType, targetTableGetter as Function<ST, Table<*>>)
                )
            )
    }
}
