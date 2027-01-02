package org.babyfish.jimmer.sql.ast.impl.query

import org.babyfish.jimmer.meta.ImmutableProp
import org.babyfish.jimmer.meta.ImmutableType
import org.babyfish.jimmer.sql.ast.Selection
import org.babyfish.jimmer.sql.ast.impl.AstContext
import org.babyfish.jimmer.sql.ast.impl.base.BaseTableImplementor
import org.babyfish.jimmer.sql.ast.impl.base.BaseTableOwner
import org.babyfish.jimmer.sql.ast.impl.table.RealTable
import org.babyfish.jimmer.sql.ast.impl.table.TableImplementor
import org.babyfish.jimmer.sql.ast.impl.table.TableLikeImplementor
import org.babyfish.jimmer.sql.ast.impl.table.TableProxies
import org.babyfish.jimmer.sql.ast.table.Table
import org.babyfish.jimmer.sql.fetcher.Fetcher
import org.babyfish.jimmer.sql.fetcher.Field
import org.babyfish.jimmer.sql.meta.EmbeddedColumns
import org.babyfish.jimmer.sql.meta.JoinTemplate
import org.babyfish.jimmer.sql.meta.Storage
import org.babyfish.jimmer.sql.runtime.TableUsedState
import java.util.ArrayList
import java.util.HashSet
import java.util.IdentityHashMap
import java.util.LinkedHashSet
import java.util.Collections

open class TableUsageCollector : TableUsageVisitor {

    private var propagatingBaseTableOwners: MutableSet<BaseTableOwner>? = null

    private val rootTables = ArrayList<RealTable>()

    private val tableStateMap: MutableMap<RealTable, TableUsedState> =
        IdentityHashMap<RealTable, TableUsedState>(1)

    private var joinedTypeBranchTableRequirements:
        MutableMap<TableImplementor<*>, MutableSet<ImmutableType>>? = null

    private val baseQueryExportUsagesBuilder = BaseQueryExportUsages.Builder()

    constructor(ctx: AstContext) : super(ctx)

    constructor(ctx: AstContext, queryAnalysis: QueryAnalysis) : super(ctx, queryAnalysis)

    fun toTableUsages(): TableUsages {
        return TableUsages(rootTables, tableStateMap)
    }

    internal fun toBaseQueryExportUsages(): BaseQueryExportUsages {
        return baseQueryExportUsagesBuilder.build()
    }

    internal fun toJoinedTypeBranchTableUsages(): JoinedTypeBranchTableUsages {
        val requirements = joinedTypeBranchTableRequirements
        return if (requirements != null) {
            JoinedTypeBranchTableUsages(requirements)
        } else {
            JoinedTypeBranchTableUsages.EMPTY
        }
    }

    /**
     * Mutation statements are rendered without query analysis, so the additional
     * JOINED-inheritance stage tables required by joined (non-root) tables are
     * exported to the AST context, where the renderer can find them.
     * The stage tables of the mutation root table are rendered by the mutation itself.
     */
    fun applyJoinedTypeStageTablesTo(astContext: AstContext) {
        val requirements = joinedTypeBranchTableRequirements ?: return
        for ((tableImplementor, stageTypes) in requirements) {
            if (tableImplementor.parent != null) {
                for (stageType in stageTypes) {
                    astContext.useJoinedTypeStageTable(tableImplementor, stageType)
                }
            }
        }
    }

    fun isJoinedTypeBranchTableRequired(table: TableImplementor<*>): Boolean {
        val requirements = joinedTypeBranchTableRequirements
        return requirements != null && requirements.containsKey(table)
    }

    override fun visitTableReference(table: RealTable, prop: ImmutableProp?, rawId: Boolean) {
        collectJoinedTypeBranchTableRequirement(table, prop)
        collectJoinedTypeBranchJoinSourceRequirement(table)
        super.visitTableReference(table, prop, rawId)
    }

    override fun addRootTable(table: RealTable) {
        rootTables.add(table)
    }

    override fun useTableId(table: RealTable) {
        if (table !in tableStateMap) {
            tableStateMap[table] = TableUsedState.ID_ONLY
        }
    }

    override fun useTable(table: RealTable) {
        tableStateMap[table] = TableUsedState.USED
    }

    override fun visitTableFetcherField(table: RealTable, field: Field) {
        collectJoinedTypeBranchTableRequirement(table, field.prop)
        val baseTableOwner = table.baseTableOwner
        if (baseTableOwner == null) {
            super.visitTableFetcherField(table, field)
            return
        }
        val prop = field.prop
        val storage = prop.getStorage<Storage>(astContext.sqlClient.metadataStrategy)
        val childFetcher = field.childFetcher
        if (storage is EmbeddedColumns && childFetcher != null) {
            use(table)
            baseQueryExportUsagesBuilder.requireTableColumns(
                canonicalTableOwner(baseTableOwner),
                table,
                prop,
                embeddedColumnNames(storage, childFetcher)
            )
            useResolvedBaseTable(baseTableOwner)
            return
        }
        baseQueryExportUsagesBuilder.requireTableReference(
            canonicalTableOwner(baseTableOwner),
            table,
            prop,
            false
        )
        useResolvedBaseTable(baseTableOwner)
    }

    override fun visitBaseTableReference(
        owner: BaseTableOwner,
        table: RealTable,
        prop: ImmutableProp?,
        rawId: Boolean
    ) {
        if (prop == null) {
            baseQueryExportUsagesBuilder.requireFullRowExport(canonicalTableOwner(owner))
        } else {
            baseQueryExportUsagesBuilder.requireTableReference(
                canonicalTableOwner(owner),
                table,
                prop,
                rawId
            )
        }
        val selection = owner.baseTable.query.getSelections()[owner.index]
        if (selection is Table<*> && BaseTableOwner.of(selection) != null) {
            val baseTable = astContext.resolveBaseTable(owner.baseTable)!!
            val selectedTable = baseTable.selections[owner.index] as Table<*>
            val selectedRealTable = realTableForAnalysis(
                TableProxies.resolve(selectedTable, astContext)
            )
            if (propagatingBaseTableOwners == null) {
                propagatingBaseTableOwners = HashSet()
            }
            val propagatingOwners = propagatingBaseTableOwners!!
            if (!propagatingOwners.add(owner)) {
                return
            }
            try {
                owner.visitOwnerStatementChain(astContext, Runnable {
                    val sourceTable = TableProxies.resolve(selection as Table<*>, astContext)
                    propagateBaseTableReference(table, selectedRealTable, sourceTable, prop, rawId)
                })
            } finally {
                propagatingOwners.remove(owner)
            }
        }
    }

    private fun propagateBaseTableReference(
        table: RealTable,
        selectedTable: RealTable,
        sourceTable: TableImplementor<*>,
        prop: ImmutableProp?,
        rawId: Boolean
    ) {
        if (table === selectedTable) {
            visitTableReference(realTableForAnalysis(sourceTable), prop, rawId)
            return
        }
        var child: RealTable? = table
        while (child != null) {
            val parent = child.parent
            if (parent === selectedTable &&
                child.tableLikeImplementor is TableImplementor<*>
            ) {
                val childTable = child.tableLikeImplementor as TableImplementor<*>
                val joinProp = childTable.joinProp
                if (joinProp != null && joinProp.sqlTemplate !is JoinTemplate) {
                    val sourceProp = if (childTable.isInverse || joinProp.isMiddleTableDefinition) {
                        sourceTable.immutableType.idProp
                    } else {
                        joinProp
                    }
                    visitTableReference(realTableForAnalysis(sourceTable), sourceProp, false)
                }
                return
            }
            child = child.parent
        }
    }

    override fun visitBaseTableExpression(baseTableOwner: BaseTableOwner) {
        baseQueryExportUsagesBuilder.requireExpressionExport(canonicalTableOwner(baseTableOwner))
        useResolvedBaseTable(baseTableOwner)
    }

    protected fun getTableUsedState(table: RealTable): TableUsedState {
        val state = tableStateMap[table]
        return state ?: TableUsedState.NONE
    }

    private fun collectJoinedTypeBranchTableRequirement(table: RealTable, prop: ImmutableProp?) {
        val implementor = table.tableLikeImplementor
        if (implementor is TableImplementor<*>) {
            val stageType = implementor.joinedTypeAdditionalTableType(prop)
            if (stageType != null) {
                joinedTypeBranchTableRequirements()
                    .computeIfAbsent(implementor) { LinkedHashSet() }
                    .add(stageType)
            }
        }
    }

    // A JOINED-inheritance foreign key can live in a physical stage other
    // than the source path's main table. A join that reads the source FK
    // column directly must therefore require the stage that owns that column.
    // The exclusions below mirror the plain-column join conditions of
    // RealTableImpl.renderJoin: skip inverse, middle-table and SQL-template joins,
    // which never read a raw parent foreign key column.
    private fun collectJoinedTypeBranchJoinSourceRequirement(table: RealTable) {
        var current: RealTable? = table
        while (current != null) {
            val implementor = current.tableLikeImplementor
            if (implementor !is TableImplementor<*>) {
                return
            }
            val joinProp = implementor.joinProp
            if (joinProp == null ||
                implementor.isInverse ||
                joinProp.isMiddleTableDefinition ||
                joinProp.sqlTemplate is JoinTemplate
            ) {
                current = current.parent
                continue
            }
            val parent = current.parent
            if (parent != null) {
                collectJoinedTypeBranchTableRequirement(parent, joinProp)
            }
            current = current.parent
        }
    }

    private fun joinedTypeBranchTableRequirements():
        MutableMap<TableImplementor<*>, MutableSet<ImmutableType>> {
        var requirements = joinedTypeBranchTableRequirements
        if (requirements == null) {
            requirements = IdentityHashMap()
            joinedTypeBranchTableRequirements = requirements
        }
        return requirements
    }

    private fun canonicalTableOwner(baseTableOwner: BaseTableOwner): BaseTableOwner {
        val canonicalOwner = astContext.resolveBaseTableOwner(baseTableOwner) ?: baseTableOwner
        baseQueryExportUsagesBuilder.registerCanonicalOwner(baseTableOwner, canonicalOwner)
        return canonicalOwner
    }

    private fun useResolvedBaseTable(baseTableOwner: BaseTableOwner) {
        val baseTable = astContext.resolveBaseTable(baseTableOwner.baseTable)
        if (baseTable != null) {
            use(realTable(baseTable))
        }
    }

    private fun embeddedColumnNames(
        columns: EmbeddedColumns,
        fetcher: Fetcher<*>
    ): Collection<String> {
        val columnNames = ArrayList<String>()
        collectEmbeddedColumnNames(columns, fetcher, "", columnNames)
        return columnNames
    }

    private fun collectEmbeddedColumnNames(
        columns: EmbeddedColumns,
        fetcher: Fetcher<*>,
        path: String,
        columnNames: MutableList<String>
    ) {
        for (field in fetcher.fieldMap.values) {
            val propName = field.prop.name
            val childPath = if (path.isEmpty()) propName else "$path.$propName"
            val childFetcher = field.childFetcher
            if (childFetcher == null) {
                val partial = columns.partial(childPath)
                val size = partial.size()
                for (i in 0 until size) {
                    columnNames.add(partial.name(i))
                }
            } else {
                collectEmbeddedColumnNames(columns, childFetcher, childPath, columnNames)
            }
        }
    }
}
