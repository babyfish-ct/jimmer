package org.babyfish.jimmer.sql.cache

import org.babyfish.jimmer.meta.ImmutableProp
import org.babyfish.jimmer.meta.ImmutableType
import org.babyfish.jimmer.meta.TypedProp
import org.babyfish.jimmer.sql.ast.table.Table

open class CacheDisableConfig {

    private var disableAll = false

    private val disabledTypes = HashSet<ImmutableType>()

    private val disabledProps = HashSet<ImmutableProp>()

    open fun disableAll() {
        disableAll = true
    }

    open fun disable(entityType: Class<*>) {
        disabledTypes.add(ImmutableType.get(entityType))
    }

    open fun disable(type: ImmutableType) {
        disabledTypes.add(type)
    }

    open fun <ST : Table<*>> disable(prop: TypedProp<*, *>) {
        disabledProps.add(prop.unwrap())
    }

    open fun disable(prop: ImmutableProp) {
        disabledProps.add(prop)
    }

    open fun isDisableAll(): Boolean = disableAll

    open fun getDisabledTypes(): Set<ImmutableType> = disabledTypes

    open fun getDisabledProps(): Set<ImmutableProp> = disabledProps
}
