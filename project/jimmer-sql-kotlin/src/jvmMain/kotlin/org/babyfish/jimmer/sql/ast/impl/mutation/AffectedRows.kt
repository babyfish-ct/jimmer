package org.babyfish.jimmer.sql.ast.impl.mutation

import org.babyfish.jimmer.meta.ImmutableProp
import org.babyfish.jimmer.meta.ImmutableType
import org.babyfish.jimmer.sql.ast.mutation.AffectedTable
import org.babyfish.jimmer.sql.runtime.MutationPath

object AffectedRows {

    @JvmStatic
    fun add(map: MutableMap<AffectedTable, Int>, type: ImmutableType, count: Int) {
        if (count != 0) {
            map.merge(AffectedTable.of(type), count, Integer::sum)
        }
    }

    @JvmStatic
    fun add(map: MutableMap<AffectedTable, Int>, path: MutationPath, count: Int) {
        if (count != 0) {
            val prop: ImmutableProp? = path.prop
            if (prop != null) {
                map.merge(AffectedTable.of(prop), count, Integer::sum)
            } else {
                val backProp = path.backProp!!
                map.merge(AffectedTable.of(backProp), count, Integer::sum)
            }
        }
    }
}
