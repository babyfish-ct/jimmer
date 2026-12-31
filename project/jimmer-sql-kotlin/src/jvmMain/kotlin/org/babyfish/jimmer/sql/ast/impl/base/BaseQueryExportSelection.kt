package org.babyfish.jimmer.sql.ast.impl.base

import org.babyfish.jimmer.sql.ast.impl.table.RealTable
import org.babyfish.jimmer.sql.meta.FormulaTemplate
import java.util.Arrays
import java.util.Collections
import java.util.Objects

open class BaseQueryExportSelection(
    export: BaseQueryExport,
    index: Int,
    val rootRealTable: RealTable?
) {

    @JvmField
    protected val export: BaseQueryExport = export

    val index: Int = index

    private val rootDepth: Int = depth(rootRealTable)

    val realBaseTable: RealTable
        get() = export.realBaseTable

    fun isTableBacked(): Boolean = rootRealTable != null

    fun isRootTable(table: RealTable?): Boolean {
        val root = rootRealTable ?: return false
        return table === root ||
            depth(table) == rootDepth && samePath(table, root)
    }

    fun containsTable(table: RealTable): Boolean =
        rootRealTable != null && relativeDepth(table) != -1

    fun columnIndex(table: RealTable, columnName: String, foreignKeyInBaseQuery: Boolean): Int =
        export
            .column(this, tableKeys(table), columnName, foreignKeyInBaseQuery)!!
            .index

    fun columnIndexOrNull(table: RealTable, columnName: String, foreignKeyInBaseQuery: Boolean): Int? =
        export.columnIndexOrNull(this, tableKeys(table), columnName, foreignKeyInBaseQuery)

    fun columnIndexIfContained(table: RealTable, columnName: String, foreignKeyInBaseQuery: Boolean): Int? {
        val tableKeys = tableKeysOrNull(table)
        return if (tableKeys != null) {
            export.columnIndexOrNull(this, tableKeys, columnName, foreignKeyInBaseQuery)
        } else {
            null
        }
    }

    fun formulaIndex(table: RealTable, formula: FormulaTemplate): Int =
        export
            .formula(this, tableKeys(table), formula)!!
            .index

    fun formulaIndexIfContained(table: RealTable, formula: FormulaTemplate): Int? {
        val tableKeys = tableKeysOrNull(table)
        return if (tableKeys != null) {
            export.formula(this, tableKeys, formula)?.index
        } else {
            null
        }
    }

    fun expressionIndex(): Int = export.expressionIndex(this)

    fun columns(): Collection<BaseQueryExportColumn> = export.columns(index)

    protected fun tableKeys(table: RealTable): List<RealTable.Key> {
        if (rootRealTable == null) {
            throw IllegalStateException("Current base-query selection is not table-backed")
        }
        val tableKeys = tableKeysOrNull(table)
            ?: throw IllegalArgumentException("The table is not inside the current base-query selection")
        return tableKeys
    }

    private fun tableKeysOrNull(table: RealTable): List<RealTable.Key>? {
        val relativeDepth = relativeDepth(table)
        if (relativeDepth == -1) {
            return null
        }
        if (relativeDepth == 0) {
            // Foreign-key id-view exports can be selected from a joined table while
            // their physical columns are stored on that table's parent. They still
            // belong to the selected row export, whose structured path is empty.
            return Collections.emptyList()
        }
        val tableKeys = arrayOfNulls<RealTable.Key>(relativeDepth)
        var current: RealTable? = table
        for (i in relativeDepth - 1 downTo 0) {
            val cur = current!!
            tableKeys[i] = cur.key
            current = cur.parent
        }
        @Suppress("UNCHECKED_CAST")
        return Arrays.asList(*(tableKeys as Array<RealTable.Key>))
    }

    private fun relativeDepth(table: RealTable): Int {
        val root = rootRealTable ?: return -1
        if (table === root) {
            return 0
        }
        val tableDepth = depth(table)
        if (tableDepth <= rootDepth) {
            var rootAncestor = root
            for (i in tableDepth until rootDepth) {
                rootAncestor = rootAncestor.parent!!
            }
            return if (samePath(table, rootAncestor)) 0 else -1
        }
        val relativeDepth = tableDepth - rootDepth
        var current: RealTable? = table
        for (i in 0 until relativeDepth) {
            val cur = current!!
            if (cur.tableLikeImplementor.weakJoinHandle != null) {
                return -1
            }
            current = cur.parent
        }
        return if (samePath(current, root)) relativeDepth else -1
    }
}

private fun samePath(a: RealTable?, b: RealTable?): Boolean {
    var x = a
    var y = b
    while (x !== y) {
        if (x == null || y == null || x.key != y.key) {
            return false
        }
        x = x.parent
        y = y.parent
    }
    return true
}

private fun depth(table: RealTable?): Int {
    var depth = 0
    var current = table
    while (current != null) {
        depth++
        current = current.parent
    }
    return depth
}
