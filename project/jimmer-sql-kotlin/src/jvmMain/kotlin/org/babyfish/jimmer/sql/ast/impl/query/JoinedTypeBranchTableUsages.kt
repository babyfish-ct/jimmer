package org.babyfish.jimmer.sql.ast.impl.query

import org.babyfish.jimmer.meta.ImmutableType
import org.babyfish.jimmer.sql.ast.impl.table.TableImplementor
import java.util.Collections

internal class JoinedTypeBranchTableUsages(
    private val requiredStageTypes: Map<TableImplementor<*>, Set<ImmutableType>>
) {

    fun isRequired(table: TableImplementor<*>, stageType: ImmutableType): Boolean =
        stageTypes(table).contains(stageType)

    fun stageTypes(table: TableImplementor<*>): Set<ImmutableType> =
        requiredStageTypes[table] ?: Collections.emptySet()

    companion object {

        @JvmField
        val EMPTY: JoinedTypeBranchTableUsages = JoinedTypeBranchTableUsages(Collections.emptyMap())
    }
}
