package org.babyfish.jimmer.sql.kt

import org.babyfish.jimmer.meta.ImmutableProp
import org.babyfish.jimmer.meta.ImmutableType
import org.babyfish.jimmer.sql.cache.CacheDisableConfig
import org.babyfish.jimmer.sql.compat.immutablePropOf
import org.babyfish.jimmer.sql.compat.platformClassOf
import kotlin.reflect.KClass
import kotlin.reflect.KProperty1

class KCacheDisableDsl internal constructor(
    private val javaCfg: CacheDisableConfig
) {
    fun disableAll() {
        javaCfg.disableAll()
    }

    fun disable(type: KClass<*>) {
        javaCfg.disable(platformClassOf(type))
    }

    fun disable(type: ImmutableType) {
        javaCfg.disable(type)
    }

    fun disable(prop: KProperty1<*, *>) {
        javaCfg.disable(immutablePropOf(prop))
    }

    fun disable(prop: ImmutableProp) {
        javaCfg.disable(prop)
    }
}