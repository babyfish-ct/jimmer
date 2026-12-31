package org.babyfish.jimmer.sql.ast.impl.table

import org.babyfish.jimmer.meta.ImmutableProp
import org.babyfish.jimmer.sql.ast.impl.base.BaseTableImplementor
import java.util.HashMap
import java.util.HashSet
import java.util.IdentityHashMap
import java.util.Objects

class TableAliasScope(
    expectedTableCount: Int,
    sequence: Int
) : TableAliasAllocator {

    constructor(expectedTableCount: Int) : this(expectedTableCount, 0)

    private var sequence: Int = sequence

    private val aliasBindings: MutableMap<RealTable, AliasBinding> =
        IdentityHashMap<RealTable, AliasBinding>(expectedTableCount)

    private var aliasBindingsByKey: MutableMap<TableAliasKey, AliasBinding>? = null

    private var ambiguousAliasKeys: MutableSet<TableAliasKey>? = null

    override fun allocateTableAlias(owner: TableLikeImplementor<*>): String =
        "tb_${++sequence}_"

    fun ensureAlias(table: RealTable) {
        if (isIdentityBound(table)) {
            return
        }
        val parent = table.parent
        if (parent != null) {
            ensureAlias(parent)
        }
        if (!isIdentityBound(table)) {
            bindFallback(table)
        }
    }

    fun applyAliases(table: RealTable, aliases: TableAliases) {
        if (!isIdentityBound(table)) {
            val alias = aliases.get(table)
            if (alias != null) {
                bind(table, alias.value, alias.middleValue)
            }
        }
        for (childTable in table) {
            applyAliases(childTable, aliases)
        }
    }

    private fun bind(table: RealTable, value: String?, middleValue: String?) {
        val binding = AliasBinding(value, middleValue, null, middleValue != null)
        bind(table, binding)
    }

    private fun bindLazy(
        table: RealTable,
        owner: TableLikeImplementor<*>,
        middleTableDefinition: Boolean,
        middleFirst: Boolean
    ) {
        var value: String? = null
        var middleValue: String? = null
        if (!middleTableDefinition || !middleFirst) {
            value = allocateTableAlias(owner)
        }
        if (middleTableDefinition && middleFirst) {
            middleValue = allocateTableAlias(owner)
        }
        val binding = AliasBinding(value, middleValue, owner, middleTableDefinition)
        bind(table, binding)
    }

    fun isIdentityBound(table: RealTable): Boolean =
        aliasBindings.containsKey(table)

    fun bindAlias(table: RealTable, source: RealTable) {
        val binding = binding(source)
        bind(table, binding)
    }

    private fun bindFallback(table: RealTable) {
        val owner = table.tableLikeImplementor
        if (owner is BaseTableImplementor) {
            val recursive = owner.recursive
            if (recursive != null) {
                val recursiveTable = recursive.realTable(table.key.scope)
                ensureAlias(recursiveTable)
                bindAlias(table, recursiveTable)
                return
            }
        }
        val joinProp: ImmutableProp? =
            if (owner is TableImplementor<*>) owner.joinProp else null
        val middleTableDefinition =
            joinProp != null && joinProp.isMiddleTableDefinition
        bindLazy(
            table,
            owner,
            middleTableDefinition,
            middleTableDefinition
        )
    }

    fun getAlias(table: RealTable): String =
        binding(table).value()

    fun getAliasIfBound(table: RealTable): String? =
        bindingOrNull(table)?.value()

    fun getMiddleTableAlias(table: RealTable): String? =
        binding(table).middleValue()

    fun getMiddleTableAliasIfBound(table: RealTable): String? =
        bindingOrNull(table)?.middleValue()

    private fun bind(table: RealTable, binding: AliasBinding) {
        val oldBinding = aliasBindings.put(table, binding)
        val bindingsByKey = aliasBindingsByKey
        if (bindingsByKey != null || (oldBinding != null && oldBinding !== binding)) {
            updateStructuralBindings(table, binding, bindingsByKey)
        }
    }

    private fun updateStructuralBindings(
        table: RealTable,
        binding: AliasBinding,
        aliasBindingsByKey: MutableMap<TableAliasKey, AliasBinding>?
    ) {
        if (aliasBindingsByKey != null) {
            bindByKey(aliasBindingsByKey, table, binding)
        } else {
            ambiguousAliasKeys().add(table.aliasKey)
        }
    }

    private fun bindByKey(
        aliasBindingsByKey: MutableMap<TableAliasKey, AliasBinding>,
        table: RealTable,
        binding: AliasBinding
    ) {
        val key = table.aliasKey
        val ambiguousAliasKeys = ambiguousAliasKeys
        if (ambiguousAliasKeys != null && ambiguousAliasKeys.contains(key)) {
            return
        }
        val existing = aliasBindingsByKey[key]
        if (existing == null) {
            aliasBindingsByKey[key] = binding
        } else if (existing !== binding) {
            aliasBindingsByKey.remove(key)
            ambiguousAliasKeys().add(key)
        }
    }

    private fun binding(table: RealTable): AliasBinding =
        bindingOrNull(table)
            ?: throw NullPointerException("Table alias has not been bound for $table")

    private fun bindingOrNull(table: RealTable): AliasBinding? {
        var binding = aliasBindings[table]
        if (binding != null) {
            return binding
        }
        val bindingsByKey = aliasBindingsByKey ?: run {
            val map = HashMap<TableAliasKey, AliasBinding>(aliasBindings.size)
            for ((key, value) in aliasBindings) {
                bindByKey(map, key, value)
            }
            aliasBindingsByKey = map
            map
        }
        val key = table.aliasKey
        val ambiguousAliasKeys = ambiguousAliasKeys
        if (ambiguousAliasKeys != null && ambiguousAliasKeys.contains(key)) {
            return null
        }
        binding = bindingsByKey[key]
        if (binding != null) {
            aliasBindings[table] = binding
        }
        return binding
    }

    private fun ambiguousAliasKeys(): MutableSet<TableAliasKey> {
        var result = ambiguousAliasKeys
        if (result == null) {
            result = HashSet<TableAliasKey>()
            this.ambiguousAliasKeys = result
        }
        return result
    }

    inner class AliasBinding(
        private var value: String?,
        private var middleValue: String?,
        private val owner: TableLikeImplementor<*>?,
        private val middleTableDefinition: Boolean
    ) {

        fun value(): String {
            var currentValue = value
            if (currentValue == null) {
                currentValue = allocateTableAlias(owner!!)
                value = currentValue
            }
            return currentValue
        }

        fun middleValue(): String? {
            if (!middleTableDefinition) {
                return null
            }
            var currentMiddleValue = middleValue
            if (currentMiddleValue == null) {
                currentMiddleValue = allocateTableAlias(owner!!)
                middleValue = currentMiddleValue
            }
            return currentMiddleValue
        }
    }
}
