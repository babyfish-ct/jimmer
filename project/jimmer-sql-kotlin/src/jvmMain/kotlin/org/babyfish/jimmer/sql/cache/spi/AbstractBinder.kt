package org.babyfish.jimmer.sql.cache.spi

import org.babyfish.jimmer.impl.util.StringUtil
import org.babyfish.jimmer.meta.ImmutableProp
import org.babyfish.jimmer.meta.ImmutableType
import org.babyfish.jimmer.sql.cache.chain.Binder
import org.slf4j.LoggerFactory

abstract class AbstractBinder<K> : Binder<K> {

    companion object {
        private val LOGGER = LoggerFactory.getLogger(AbstractBinder::class.java)
    }

    @JvmField
    protected val type: ImmutableType?

    @JvmField
    protected val prop: ImmutableProp?

    constructor(
        type: ImmutableType?,
        prop: ImmutableProp?
    ) {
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

    final override fun deleteAll(
        keys: Collection<@JvmSuppressWildcards K>,
        reason: Any?
    ) {
        if (reason == null || matched(reason)) {
            if (LOGGER.isInfoEnabled) {
                logDeletedKeys(keys)
            }
            deleteAllImpl(keys)
        }
    }

    protected abstract fun deleteAllImpl(keys: Collection<@JvmSuppressWildcards K>)

    protected open fun logDeletedKeys(keys: Collection<*>) {
        LOGGER.info(
            "Cache.Delete > {}: {}",
            toString(true),
            if (keys.size == 1) keys.iterator().next() else keys
        )
    }

    protected abstract fun matched(reason: Any?): Boolean

    override fun toString(): String = toString(false)

    protected open fun toString(simpleName: Boolean): String {
        val prop = this.prop
        val type = this.type
        val metadata: String = if (prop != null) {
            if (simpleName) {
                prop.declaringType.javaClass.simpleName + '.' + prop.name
            } else {
                prop.toString()
            }
        } else if (type != null) {
            if (simpleName) {
                type.javaClass.simpleName
            } else {
                type.toString()
            }
        } else {
            throw AssertionError("Internal bug")
        }
        return StringUtil.removeSuffixes(
            this.javaClass.simpleName,
            "ValueBinder",
            "HashBinder",
            "Binder"
        ) + '(' + metadata + ')'
    }
}
