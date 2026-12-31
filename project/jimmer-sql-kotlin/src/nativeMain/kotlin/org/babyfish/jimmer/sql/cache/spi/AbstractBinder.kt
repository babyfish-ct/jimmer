package org.babyfish.jimmer.sql.cache.spi

import org.babyfish.jimmer.impl.util.StringUtil
import org.babyfish.jimmer.meta.ImmutableProp
import org.babyfish.jimmer.meta.ImmutableType
import org.babyfish.jimmer.meta.immutableTypeSimpleName
import org.babyfish.jimmer.sql.cache.chain.Binder

abstract class AbstractBinder<K> : Binder<K> {
    protected val type: ImmutableType?
    protected val prop: ImmutableProp?

    constructor(type: ImmutableType?, prop: ImmutableProp?) {
        if ((type == null) == (prop == null)) {
            throw IllegalArgumentException("The nullity of type and prop must be different")
        }
        if (prop == null) {
            this.type = type
            this.prop = null
        } else {
            this.type = null
            this.prop = prop
        }
    }

    final override fun type(): ImmutableType? = type
    final override fun prop(): ImmutableProp? = prop

    final override fun deleteAll(keys: Collection<K>, reason: Any?) {
        if (reason == null || matched(reason)) {
            deleteAllImpl(keys)
        }
    }

    protected abstract fun deleteAllImpl(keys: Collection<K>)
    protected abstract fun matched(reason: Any?): Boolean

    override fun toString(): String = toString(false)

    protected open fun toString(simpleName: Boolean): String {
        val prop = this.prop
        val type = this.type
        val metadata: String = if (prop != null) {
            if (simpleName) {
                immutableTypeSimpleName(prop.declaringType) + '.' + prop.name
            } else {
                prop.toString()
            }
        } else if (type != null) {
            if (simpleName) immutableTypeSimpleName(type) else type.toString()
        } else {
            throw AssertionError("Internal bug")
        }
        return StringUtil.removeSuffixes(
            this::class.simpleName ?: "",
            "ValueBinder",
            "HashBinder",
            "Binder"
        ) + '(' + metadata + ')'
    }
}
