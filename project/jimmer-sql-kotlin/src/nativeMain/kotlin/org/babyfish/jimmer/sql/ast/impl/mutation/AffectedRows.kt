package org.babyfish.jimmer.sql.ast.impl.mutation

import kotlin.jvm.JvmStatic
import org.babyfish.jimmer.meta.ImmutableType
import org.babyfish.jimmer.sql.ast.mutation.AffectedTable
import org.babyfish.jimmer.sql.runtime.MutationPath

object AffectedRows {

    @JvmStatic
    fun add(map: MutableMap<AffectedTable, Int>, type: ImmutableType, count: Int) {
        if (count != 0) {
            val key = AffectedTable.of(type)
            map[key] = (map[key] ?: 0) + count
        }
    }

    @JvmStatic
    fun add(map: MutableMap<AffectedTable, Int>, path: MutationPath, count: Int) {
        if (count != 0) {
            val prop = path.prop ?: path.backProp
            if (prop != null) {
                val key = AffectedTable.of(prop)
                map[key] = (map[key] ?: 0) + count
            }
        }
    }
}
