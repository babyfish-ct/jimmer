package org.babyfish.jimmer.sql.ast.impl.mutation

import org.babyfish.jimmer.meta.ImmutableProp
import org.babyfish.jimmer.meta.immutablePropToOriginal
import org.babyfish.jimmer.runtime.DraftSpi
import org.babyfish.jimmer.sql.ast.impl.util.IdentityMap

class SaveResultCoverage {

    private val propMap = IdentityMap<DraftSpi, MutableSet<ImmutableProp>>()

    fun add(draft: DraftSpi, props: Collection<ImmutableProp>) {
        val coveredProps = propMap.get(draft) ?: mutableSetOf<ImmutableProp>().also {
            propMap.put(draft, it)
        }
        for (prop in props) {
            coveredProps.add(immutablePropToOriginal(prop))
        }
    }

    fun contains(draft: DraftSpi, prop: ImmutableProp): Boolean {
        val props = propMap.get(draft) ?: return false
        return props.contains(immutablePropToOriginal(prop))
    }

    fun containsAny(draft: DraftSpi): Boolean = propMap.get(draft) != null
}
