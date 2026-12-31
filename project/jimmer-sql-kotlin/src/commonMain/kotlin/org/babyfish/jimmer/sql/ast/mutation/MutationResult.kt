package org.babyfish.jimmer.sql.ast.mutation

import org.babyfish.jimmer.meta.ImmutableProp
import org.babyfish.jimmer.meta.TypedProp
import org.babyfish.jimmer.sql.compat.PlatformClass

interface MutationResult {

    val totalAffectedRowCount: Int

    val affectedRowCountMap: Map<AffectedTable, Int>

    fun getAffectedRowCount(affectTable: AffectedTable): Int

    fun getAffectedRowCount(entityType: PlatformClass<*>): Int

    fun getAffectedRowCount(associationProp: TypedProp.Association<*, *>): Int

    fun getAffectedRowCount(prop: ImmutableProp): Int
}
