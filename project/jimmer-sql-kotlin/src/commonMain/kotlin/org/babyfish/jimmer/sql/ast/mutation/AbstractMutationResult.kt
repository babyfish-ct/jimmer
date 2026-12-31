package org.babyfish.jimmer.sql.ast.mutation

import org.babyfish.jimmer.meta.ImmutableProp
import org.babyfish.jimmer.meta.TypedProp
import org.babyfish.jimmer.sql.compat.PlatformClass

open class AbstractMutationResult(affectedRowMap: Map<AffectedTable, Int>) : MutationResult {

    override val affectedRowCountMap: Map<AffectedTable, Int> = affectedRowMap

    override val totalAffectedRowCount: Int = affectedRowMap.values.sum()

    override fun getAffectedRowCount(affectTable: AffectedTable): Int =
        affectedRowCountMap[affectTable] ?: 0

    override fun getAffectedRowCount(entityType: PlatformClass<*>): Int =
        getAffectedRowCount(AffectedTable.of(entityType))

    override fun getAffectedRowCount(associationProp: TypedProp.Association<*, *>): Int =
        getAffectedRowCount(AffectedTable.of(associationProp.unwrap()))

    override fun getAffectedRowCount(prop: ImmutableProp): Int =
        getAffectedRowCount(AffectedTable.of(prop))
}
