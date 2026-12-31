package org.babyfish.jimmer.meta

import org.babyfish.jimmer.sql.InheritanceType
import org.babyfish.jimmer.sql.JoinedTableDissociateAction

class InheritanceInfo(
    val rootType: ImmutableType,
    val strategy: InheritanceType,
    val joinedTableDissociateAction: JoinedTableDissociateAction,
    val discriminatorProp: ImmutableProp
) {
    val concreteTypes: Collection<ImmutableType>
        get() = rootType.allDerivedTypes
            .filter { it.isInstantiable && it.isEntity }
            .toSet()
            .also { set ->
                if (rootType.isInstantiable) {
                    @Suppress("UNCHECKED_CAST")
                    (set as MutableSet<ImmutableType>).add(rootType)
                }
            }
}
