package org.babyfish.jimmer.sql.ast.impl.mutation

import org.babyfish.jimmer.meta.ImmutableProp
import org.babyfish.jimmer.runtime.DraftSpi
import java.util.Collections
import java.util.IdentityHashMap

class SaveResultCoverage {

    private val propMap: MutableMap<DraftSpi, MutableSet<ImmutableProp>> = IdentityHashMap()

    fun add(draft: DraftSpi, props: Collection<ImmutableProp>) {
        val coveredProps = propMap.computeIfAbsent(draft) {
            Collections.newSetFromMap(IdentityHashMap<ImmutableProp, Boolean>())
        }
        for (prop in props) {
            coveredProps.add(prop.toOriginal())
        }
    }

    fun contains(draft: DraftSpi, prop: ImmutableProp): Boolean {
        val props = propMap[draft]
        return props != null && props.contains(prop.toOriginal())
    }

    fun containsAny(draft: DraftSpi): Boolean = propMap.containsKey(draft)
}
