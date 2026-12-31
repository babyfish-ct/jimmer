package org.babyfish.jimmer.sql.ast.impl.base

import org.babyfish.jimmer.meta.ImmutableProp
import org.babyfish.jimmer.sql.ast.impl.query.QueryRenderContext
import org.babyfish.jimmer.sql.ast.impl.table.RealTable
import org.babyfish.jimmer.sql.ast.impl.table.TableImplementor
import org.babyfish.jimmer.sql.ast.impl.table.TableUtils
import org.babyfish.jimmer.sql.ast.table.spi.PropExpressionImplementor
import org.babyfish.jimmer.sql.meta.ColumnDefinition
import org.babyfish.jimmer.sql.meta.FormulaTemplate
import org.babyfish.jimmer.sql.meta.JoinTemplate
import org.babyfish.jimmer.sql.meta.MetadataStrategy
import org.babyfish.jimmer.sql.meta.SqlTemplate
import org.babyfish.jimmer.sql.runtime.JSqlClientImplementor
import java.util.Objects

class BaseQueryReadSupport(
    private val renderContext: QueryRenderContext
) {

    fun requireSelection(owner: BaseTableOwner?) {
        Objects.requireNonNull(
            selection(owner),
            "No base-query export selection is available for $owner"
        )
    }

    fun expression(owner: BaseTableOwner?): BaseQueryRead? {
        val selection = selection(owner)
        return if (selection != null) read(selection, selection.expressionIndex()) else null
    }

    fun propExpression(
        owner: BaseTableOwner?,
        expression: PropExpressionImplementor<*>,
        realTable: RealTable,
        strategy: MetadataStrategy
    ): BaseQueryRead? {
        val selection = selection(owner) ?: return null
        var table: RealTable? = null
        if (selection.isRootTable(realTable)) {
            table = realTable
        } else if (owner == BaseTableOwner.of(expression.table) && selection.isTableBacked()) {
            table = selection.rootRealTable
        }
        if (table == null) {
            return null
        }
        val template: SqlTemplate? = expression.prop.sqlTemplate
        if (template is FormulaTemplate) {
            return read(selection, selection.formulaIndex(table, template))
        }
        if (!expression.prop.isColumnDefinition) {
            return read(selection, selection.expressionIndex())
        }
        return columns(selection, table, expression.prop.getStorage<ColumnDefinition>(strategy)!!)
    }

    fun valueGetter(
        owner: BaseTableOwner?,
        expression: PropExpressionImplementor<*>,
        realTable: RealTable,
        valueProp: ImmutableProp,
        columnName: String?,
        foreignKey: Boolean,
        sqlClient: JSqlClientImplementor
    ): BaseQueryRead? {
        val selection = selection(owner) ?: return null
        var column = columnName ?: return null
        if (!selection.isTableBacked()) {
            return read(selection, selection.expressionIndex())
        }
        if (!canReadExportColumn(selection, realTable, valueProp, foreignKey, sqlClient)) {
            return null
        }
        var index = selection.columnIndexOrNull(realTable, column, foreignKey)
        val parent = realTable.parent
        if (index == null && parent != null) {
            column = foreignKeyColumnName(expression, realTable, column, foreignKey, sqlClient)
            index = selection.columnIndexOrNull(parent, column, foreignKey)
        }
        return if (index != null) read(selection, index) else null
    }

    fun column(
        owner: BaseTableOwner?,
        table: RealTable,
        columnName: String,
        foreignKeyInBaseQuery: Boolean
    ): BaseQueryRead? {
        val selection = selection(owner) ?: return null
        val index = selection.columnIndexIfContained(table, columnName, foreignKeyInBaseQuery)
        return if (index != null) read(selection, index) else null
    }

    fun formula(
        owner: BaseTableOwner?,
        table: RealTable,
        formula: FormulaTemplate
    ): BaseQueryRead? {
        val selection = selection(owner) ?: return null
        val index = selection.formulaIndexIfContained(table, formula)
        return if (index != null) read(selection, index) else null
    }

    fun canReadSelection(
        owner: BaseTableOwner?,
        table: RealTable,
        prop: ImmutableProp,
        joinProp: ImmutableProp?,
        rawId: Boolean,
        idViewAllowed: Boolean,
        sqlClient: JSqlClientImplementor
    ): Boolean {
        val selection = selection(owner) ?: return false
        return selection.isRootTable(table) ||
            canReadSelectedIdView(selection, table, prop, joinProp, rawId, idViewAllowed, sqlClient)
    }

    private fun columns(
        selection: BaseQueryExportSelection,
        table: RealTable,
        definition: ColumnDefinition
    ): BaseQueryRead {
        val size = definition.size()
        val indexes = IntArray(size)
        for (i in 0 until size) {
            indexes[i] = selection.columnIndex(table, definition.name(i), false)
        }
        return BaseQueryRead(selection.realBaseTable, indexes)
    }

    private fun read(selection: BaseQueryExportSelection, index: Int): BaseQueryRead =
        BaseQueryRead(selection.realBaseTable, index)

    private fun selection(owner: BaseTableOwner?): BaseQueryExportSelection? =
        renderContext.getBaseQueryExportSelection(owner)

    private fun canReadExportColumn(
        selection: BaseQueryExportSelection,
        realTable: RealTable,
        valueProp: ImmutableProp,
        foreignKey: Boolean,
        sqlClient: JSqlClientImplementor
    ): Boolean {
        if (selection.isRootTable(realTable)) {
            return true
        }
        val parent = realTable.parent
        val tableLikeImplementor = realTable.tableLikeImplementor
        if (!foreignKey ||
            parent == null ||
            tableLikeImplementor !is TableImplementor<*>
        ) {
            return false
        }
        val joinProp = tableLikeImplementor.joinProp
        return valueProp.isId &&
            joinProp != null &&
            joinProp.sqlTemplate !is JoinTemplate &&
            TableUtils.isRawIdAllowed(tableLikeImplementor, sqlClient) &&
            !tableLikeImplementor.isInverse &&
            !joinProp.isMiddleTableDefinition &&
            selection.containsTable(parent)
    }

    private fun canReadSelectedIdView(
        selection: BaseQueryExportSelection,
        table: RealTable,
        prop: ImmutableProp,
        joinProp: ImmutableProp?,
        rawId: Boolean,
        idViewAllowed: Boolean,
        sqlClient: JSqlClientImplementor
    ): Boolean {
        val tableLikeImplementor = table.tableLikeImplementor
        if (tableLikeImplementor !is TableImplementor<*>) {
            return false
        }
        val parent = table.parent
        return prop.isId &&
            joinProp != null &&
            joinProp.sqlTemplate !is JoinTemplate &&
            (rawId || idViewAllowed && TableUtils.isRawIdAllowed(tableLikeImplementor, sqlClient)) &&
            !tableLikeImplementor.isInverse &&
            parent != null &&
            selection.containsTable(parent)
    }

    private fun foreignKeyColumnName(
        expression: PropExpressionImplementor<*>,
        realTable: RealTable,
        targetColumnName: String,
        foreignKey: Boolean,
        sqlClient: JSqlClientImplementor
    ): String {
        val tableLikeImplementor = realTable.tableLikeImplementor
        if (!foreignKey || tableLikeImplementor !is TableImplementor<*>) {
            return targetColumnName
        }
        val joinProp = tableLikeImplementor.joinProp
        if (joinProp == null || tableLikeImplementor.isInverse || !joinProp.isColumnDefinition) {
            return targetColumnName
        }
        val targetDefinition = expression.prop.getStorage<ColumnDefinition>(sqlClient.metadataStrategy)!!
        val index = targetDefinition.index(targetColumnName)
        if (index == -1) {
            return targetColumnName
        }
        val parentDefinition = joinProp.getStorage<ColumnDefinition>(sqlClient.metadataStrategy)!!
        return parentDefinition.name(index)
    }
}
