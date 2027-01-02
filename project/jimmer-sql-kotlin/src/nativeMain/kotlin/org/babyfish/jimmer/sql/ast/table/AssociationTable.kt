package org.babyfish.jimmer.sql.ast.table

import org.babyfish.jimmer.sql.association.Association
import org.babyfish.jimmer.sql.ast.PropExpression

interface AssociationTable<
    SE : Any,
    ST : Table<SE>,
    TE : Any,
    TT : Table<TE>
> : TableEx<Association<SE, TE>> {

    fun source(): ST = join<ST>("source")

    fun <SID> sourceId(): PropExpression<SID> = getAssociatedId<SID>("source")

    fun target(): TT = join<TT>("target")

    fun <TID> targetId(): PropExpression<TID> = getAssociatedId<TID>("target")
}
