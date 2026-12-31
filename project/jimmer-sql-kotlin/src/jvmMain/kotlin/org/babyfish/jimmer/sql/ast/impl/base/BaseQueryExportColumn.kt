package org.babyfish.jimmer.sql.ast.impl.base

import org.babyfish.jimmer.sql.ast.impl.table.RealTable
import org.babyfish.jimmer.sql.meta.FormulaTemplate
import java.util.Objects

class BaseQueryExportColumn private constructor(
    val tableKeys: List<RealTable.Key>,
    val name: String?,
    val formula: FormulaTemplate?,
    val isForeignKeyInBaseQuery: Boolean,
    val role: BaseQueryExportColumnRole,
    val index: Int
) {

    constructor(
        tableKeys: List<RealTable.Key>,
        name: String,
        foreignKeyInBaseQuery: Boolean,
        role: BaseQueryExportColumnRole,
        index: Int
    ) : this(tableKeys, name, null, foreignKeyInBaseQuery, role, index)

    constructor(
        tableKeys: List<RealTable.Key>,
        formula: FormulaTemplate,
        index: Int
    ) : this(tableKeys, null, formula, false, BaseQueryExportColumnRole.SELECTION, index)

    fun key(): Key = Key(tableKeys, name, formula, isForeignKeyInBaseQuery)

    class Key(
        val tableKeys: List<RealTable.Key>,
        val name: String?,
        val formula: FormulaTemplate?,
        val isForeignKeyInBaseQuery: Boolean
    ) {

        override fun hashCode(): Int {
            var result = tableKeys.hashCode()
            result = 31 * result + (name?.hashCode() ?: 0)
            result = 31 * result + (formula?.hashCode() ?: 0)
            result = 31 * result + isForeignKeyInBaseQuery.hashCode()
            return result
        }

        override fun equals(o: Any?): Boolean {
            if (o == null || javaClass != o.javaClass) {
                return false
            }
            val that = o as Key
            return tableKeys == that.tableKeys &&
                name == that.name &&
                formula == that.formula &&
                isForeignKeyInBaseQuery == that.isForeignKeyInBaseQuery
        }

        override fun toString(): String =
            "Key{tableKeys=$tableKeys, name='$name', formula=$formula, foreignKeyInBaseQuery=$isForeignKeyInBaseQuery}"
    }
}
