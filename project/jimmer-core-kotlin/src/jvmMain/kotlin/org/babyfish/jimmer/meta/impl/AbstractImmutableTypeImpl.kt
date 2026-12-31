package org.babyfish.jimmer.meta.impl

import org.babyfish.jimmer.meta.ImmutableProp
import org.babyfish.jimmer.meta.ImmutableType
import org.babyfish.jimmer.meta.InheritanceInfo
import org.babyfish.jimmer.sql.meta.MetadataStrategy
import org.babyfish.jimmer.sql.meta.impl.DatabaseIdentifiers
import org.babyfish.jimmer.sql.meta.impl.MetaCache
import org.babyfish.jimmer.sql.meta.impl.PropChains

abstract class AbstractImmutableTypeImpl : ImmutableType {

    private val chainMapCache: MetaCache<Map<String, List<ImmutableProp>>> =
        MetaCache { PropChains.of(this, it) }

    override fun getPropChain(columnName: String, strategy: MetadataStrategy, nullable: Boolean): List<ImmutableProp> {
        val chainMap = chainMapCache.get(strategy)
        val chain = chainMap[DatabaseIdentifiers.comparableIdentifier(columnName)]
        if (chain == null && !nullable) {
            throw IllegalArgumentException(
                "There is no property chain whose column name is \"$columnName\" in type \"$this\""
            )
        }
        return unsafeCast(chain)
    }

    open fun validateColumnUniqueness(strategy: MetadataStrategy) {
        chainMapCache.get(strategy)
    }

    override val inheritanceRoot: ImmutableType? = null

    override val inheritanceInfo: InheritanceInfo? = null

    override val isInstantiable: Boolean = false

    override val directDerivedTypes: Set<ImmutableType> = emptySet()

    override val allDerivedTypes: Set<ImmutableType> = emptySet()

    override val discriminatorValue: String? = null
}

@Suppress("UNCHECKED_CAST")
private fun <T> unsafeCast(value: Any?): T = value as T
