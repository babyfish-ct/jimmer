package org.babyfish.jimmer.sql.ast.impl.table

import org.babyfish.jimmer.meta.ImmutableProp
import org.babyfish.jimmer.sql.ast.impl.base.BaseTableImplementor
import org.babyfish.jimmer.sql.runtime.TableUsedState
import java.util.ArrayList
import java.util.Collections
import java.util.HashMap
import java.util.IdentityHashMap

class TableAliases private constructor(
    private val aliasMap: MutableMap<RealTable, Alias>
) {

    private var sequence: Int = 0

    private var primaryTable: RealTable? = null

    private var additionalTables: MutableList<RealTable>? = null

    private var aliasMapByKey: MutableMap<TableAliasKey, Alias>? = null

    fun get(table: RealTable): Alias? {
        val alias = aliasMap[table]
        if (alias != null || aliasMap.isEmpty()) {
            return alias
        }
        var mapByKey = aliasMapByKey
        if (mapByKey == null) {
            mapByKey = createAliasMapByKey()
            aliasMapByKey = mapByKey
        }
        return mapByKey[table.aliasKey]
    }

    val aliasCount: Int
        get() = sequence

    private fun put(table: RealTable, alias: Alias) {
        aliasMap[table] = alias
        if (primaryTable == null) {
            primaryTable = table
            return
        }
        var list = additionalTables
        if (list == null) {
            list = ArrayList()
            additionalTables = list
        }
        list.add(table)
    }

    private fun createAliasMapByKey(): MutableMap<TableAliasKey, Alias> {
        val mapByKey = HashMap<TableAliasKey, Alias>()
        val primaryTable = primaryTable
        if (primaryTable != null) {
            mapByKey[primaryTable.aliasKey] = aliasMap[primaryTable]!!
        }
        val additionalTables = additionalTables
        if (additionalTables != null) {
            for (table in additionalTables) {
                mapByKey[table.aliasKey] = aliasMap[table]!!
            }
        }
        return mapByKey
    }

    private fun allocateMiddleAlias(owner: TableLikeImplementor<*>): String? {
        val joinProp: ImmutableProp? =
            if (owner is TableImplementor<*>) owner.joinProp else null
        return if (joinProp != null && joinProp.isMiddleTableDefinition) {
            allocateTableAlias()
        } else {
            null
        }
    }

    private fun allocateTableAlias(): String =
        "tb_${++sequence}_"

    class Alias(
        val value: String,
        val middleValue: String?
    )

    companion object {

        @JvmField
        val EMPTY: TableAliases = TableAliases(Collections.emptyMap<RealTable, Alias>())

        @JvmStatic
        fun allocate(
            rootTables: Collection<@JvmSuppressWildcards RealTable>,
            tableStateMap: Map<@JvmSuppressWildcards RealTable, @JvmSuppressWildcards TableUsedState>
        ): TableAliases {
            if (rootTables.isEmpty()) {
                return EMPTY
            }
            val aliasMap = IdentityHashMap<RealTable, Alias>(
                maxOf(rootTables.size, tableStateMap.size)
            )
            val aliases = TableAliases(aliasMap)
            for (rootTable in rootTables) {
                allocate(rootTable, true, tableStateMap, aliases)
            }
            return aliases
        }

        private fun allocate(
            table: RealTable,
            root: Boolean,
            tableStateMap: Map<RealTable, TableUsedState>,
            aliases: TableAliases
        ) {
            if (aliases.aliasMap.containsKey(table)) {
                return
            }
            if (!root && !isUsed(table, tableStateMap)) {
                for (childTable in table) {
                    allocate(childTable, false, tableStateMap, aliases)
                }
                return
            }
            val owner = table.tableLikeImplementor
            if (owner is BaseTableImplementor) {
                val recursive = owner.recursive
                if (recursive != null) {
                    val recursiveTable = recursive.realTable(table.key.scope)
                    allocate(recursiveTable, true, tableStateMap, aliases)
                    val recursiveAlias = aliases.aliasMap[recursiveTable]
                    if (recursiveAlias != null) {
                        aliases.put(table, recursiveAlias)
                    }
                    return
                }
            }
            val middleAlias = aliases.allocateMiddleAlias(owner)
            val alias = Alias(aliases.allocateTableAlias(), middleAlias)
            aliases.put(table, alias)
            for (childTable in table) {
                allocate(childTable, false, tableStateMap, aliases)
            }
        }

        private fun isUsed(
            table: RealTable,
            tableStateMap: Map<RealTable, TableUsedState>
        ): Boolean {
            val state = tableStateMap[table]
            return state == TableUsedState.USED
        }
    }
}
