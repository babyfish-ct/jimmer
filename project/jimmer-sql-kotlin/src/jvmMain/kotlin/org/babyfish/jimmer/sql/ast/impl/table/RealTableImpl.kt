package org.babyfish.jimmer.sql.ast.impl.table

import org.babyfish.jimmer.meta.ImmutableProp
import org.babyfish.jimmer.meta.ImmutableType
import org.babyfish.jimmer.meta.InheritanceInfo
import org.babyfish.jimmer.meta.LogicalDeletedInfo
import org.babyfish.jimmer.sql.InheritanceType
import org.babyfish.jimmer.sql.JSqlClient
import org.babyfish.jimmer.sql.JoinType
import org.babyfish.jimmer.sql.association.meta.AssociationProp
import org.babyfish.jimmer.sql.ast.Predicate
import org.babyfish.jimmer.sql.ast.Selection
import org.babyfish.jimmer.sql.ast.impl.AbstractMutableStatementImpl
import org.babyfish.jimmer.sql.ast.impl.Ast
import org.babyfish.jimmer.sql.ast.impl.AstContext
import org.babyfish.jimmer.sql.ast.impl.base.BaseQueryRead
import org.babyfish.jimmer.sql.ast.impl.base.BaseQueryReadSupport
import org.babyfish.jimmer.sql.ast.impl.base.BaseTableImplementor
import org.babyfish.jimmer.sql.ast.impl.base.BaseTableOwner
import org.babyfish.jimmer.sql.ast.impl.query.QueryRenderContext
import org.babyfish.jimmer.sql.ast.impl.query.TableUsageVisitor
import org.babyfish.jimmer.sql.ast.impl.render.AbstractSqlBuilder
import org.babyfish.jimmer.sql.ast.impl.util.AbstractDataManager
import org.babyfish.jimmer.sql.ast.table.Table
import org.babyfish.jimmer.sql.ast.table.spi.TableLike
import org.babyfish.jimmer.sql.meta.ColumnDefinition
import org.babyfish.jimmer.sql.meta.FormulaTemplate
import org.babyfish.jimmer.sql.meta.JoinTableFilterInfo
import org.babyfish.jimmer.sql.meta.JoinTemplate
import org.babyfish.jimmer.sql.meta.MetadataStrategy
import org.babyfish.jimmer.sql.meta.MiddleTable
import org.babyfish.jimmer.sql.meta.MultipleJoinColumns
import org.babyfish.jimmer.sql.meta.SingleColumn
import org.babyfish.jimmer.sql.meta.SqlTemplate
import org.babyfish.jimmer.sql.runtime.LogicalDeletedBehavior
import org.babyfish.jimmer.sql.runtime.SqlBuilder
import org.babyfish.jimmer.sql.runtime.TableUsedState
import java.util.ArrayList
import java.util.Collections
import java.util.Objects
import java.util.function.BiPredicate
import java.util.function.Function

class RealTableImpl private constructor(
    override val key: RealTable.Key,
    private val owner: TableLikeImplementor<*>,
    override val parent: RealTableImpl?
) : AbstractDataManager<RealTable.Key, RealTable>(), RealTable {

    private var joinType: JoinType

    private val joinPredicate: Predicate?

    @Volatile
    private var cachedAliasKey: TableAliasKey? = null

    init {
        val jp: Predicate?
        if (owner is BaseTableImplementor) {
            joinType = owner.joinType
            val handle = owner.weakJoinHandle
            if (handle != null) {
                val sourceImplementor = owner.parent
                val sourceLike: TableLike<*> =
                    if (sourceImplementor is BaseTableImplementor) {
                        sourceImplementor.toSymbol()
                    } else {
                        TableUtils.disableJoin(
                            TableProxies.wrap<Table<*>>(sourceImplementor as Table<*>),
                            "For the weak join operation from a " +
                                "regular table to a base table, the strong join " +
                                "is not allowed on the regular table side (source side)."
                        )
                    }
                jp = handle.createPredicate(
                    sourceLike,
                    owner.toSymbol(),
                    owner.statement
                )
            } else {
                jp = null
            }
        } else {
            val tableImpl = owner as TableImpl<*>
            joinType = tableImpl.joinType
            val handle = owner.weakJoinHandle
            if (handle != null) {
                jp = handle.createPredicate(
                    owner.parent!!,
                    owner,
                    owner.statement
                )
            } else {
                jp = null
            }
        }
        joinPredicate = jp
    }

    constructor(owner: TableLikeImplementor<*>) : this(
        RealTable.Key(null, false, null, null),
        owner,
        null
    )

    final override val tableLikeImplementor: TableLikeImplementor<*>
        get() = owner

    override fun child(key: RealTable.Key): RealTable {
        var child = getValue(key) as RealTableImpl?
        if (child != null) {
            if (child.joinType != owner.joinType) {
                child.joinType = JoinType.INNER
            }
            return child
        }
        child = RealTableImpl(key, owner, this)
        putValue(key, child, BiPredicate<RealTable, RealTable> { a, b -> lessThan(a, b) })
        return child
    }

    fun child(scope: JoinTypeMergeScope?, owner: TableImpl<*>): RealTableImpl =
        child(scope, owner, null)

    fun child(
        scope: JoinTypeMergeScope?,
        owner: TableImpl<*>,
        requiredJoinType: JoinType?
    ): RealTableImpl {
        val key = RealTable.Key(
            scope,
            owner.isInverse,
            owner.joinProp,
            owner.weakJoinHandle,
            if (owner.isTreated) owner.immutableType else null
        )
        val joinType = requiredJoinType ?: owner.joinType
        var child = getValue(key) as RealTableImpl?
        if (child != null) {
            if (child.joinType != joinType) {
                child.joinType = JoinType.INNER
            }
            return child
        }
        child = RealTableImpl(key, owner, this)
        child.joinType = joinType
        putValue(key, child, BiPredicate<RealTable, RealTable> { a, b -> lessThan(a, b) })
        return child
    }

    fun child(scope: JoinTypeMergeScope?, owner: BaseTableImplementor): RealTableImpl {
        val key = RealTable.Key(scope, false, null, owner.weakJoinHandle)
        var child = getValue(key) as RealTableImpl?
        if (child != null) {
            if (child.joinType != owner.joinType) {
                child.joinType = JoinType.INNER
            }
            return child
        }
        child = RealTableImpl(key, owner, this)
        putValue(key, child, BiPredicate<RealTable, RealTable> { a, b -> lessThan(a, b) })
        return child
    }

    override fun isOptimizableBridgeTo(child: RealTable, ctx: AstContext): Boolean {
        if (parent == null) {
            return false
        }
        if (owner !is TableImplementor<*>) {
            return false
        }
        val childImplementor = child.tableLikeImplementor as? TableImplementor<*> ?: return false
        val bridgeImplementor = owner as TableImplementor<*>
        val bridgeProp: ImmutableProp? = bridgeImplementor.joinProp
        val childProp: ImmutableProp? = childImplementor.joinProp
        return bridgeImplementor.weakJoinHandle == null &&
            childImplementor.weakJoinHandle == null &&
            !bridgeImplementor.isInverse &&
            childImplementor.isInverse &&
            bridgeImplementor.joinType == JoinType.INNER &&
            childImplementor.joinType == JoinType.INNER &&
            bridgeProp != null &&
            bridgeProp.isMappedId &&
            childProp === bridgeProp &&
            ctx.statement.getFilterPredicate(bridgeImplementor, ctx) == null
    }

    override fun isMappedIdColumnSource(ctx: AstContext): Boolean {
        if (parent == null || owner !is TableImpl<*>) {
            return false
        }
        val tableOwner = owner as TableImpl<*>
        val joinProp: ImmutableProp? = tableOwner.joinProp
        return joinProp != null &&
            joinProp.isMappedId &&
            !tableOwner.isInverse &&
            tableOwner.weakJoinHandle == null &&
            !joinProp.isMiddleTableDefinition &&
            joinProp.sqlTemplate !is JoinTemplate &&
            ctx.statement.getFilterPredicate(tableOwner, ctx) == null
    }

    override val aliasKey: TableAliasKey
        get() {
            var aliasKey = cachedAliasKey
            if (aliasKey == null) {
                aliasKey = TableAliasKey.create(this)
                cachedAliasKey = aliasKey
            }
            return aliasKey
        }

    override val baseTableOwner: BaseTableOwner?
        get() = (owner as? TableImplementor<*>)?.baseTableOwner

    override fun use(visitor: TableUsageVisitor) {
        if (joinPredicate != null) {
            (joinPredicate as Ast).accept(visitor)
        }
        for (childTable in this) {
            childTable.use(visitor)
        }
    }

    override fun renderJoinAsFrom(builder: SqlBuilder, mode: TableImplementor.RenderMode) {
        if (mode == TableImplementor.RenderMode.NORMAL) {
            throw IllegalStateException("Internal bug: renderJoinAsFrom does not accept render mode ALL")
        }
        val usedState = builder.astContext!!.getTableUsedState(this)
        if (usedState != TableUsedState.NONE) {
            if (mode == TableImplementor.RenderMode.FROM_ONLY || mode == TableImplementor.RenderMode.WHERE_ONLY) {
                builder.separator()
            }
            renderSelf(builder, mode, false)
            if (mode == TableImplementor.RenderMode.DEEPER_JOIN_ONLY) {
                for (childTable in this) {
                    childTable.renderTo(builder, false)
                }
            }
        }
    }

    override fun renderTo(builder: AbstractSqlBuilder<*>, cte: Boolean) {
        val owner = this.owner
        val sqlBuilder = builder.assertSimple()
        val usedState = sqlBuilder.astContext!!.getTableUsedState(this)
        if (owner.parent == null || usedState != TableUsedState.NONE) {
            if (owner is BaseTableImplementor) {
                val astContext = builder.assertSimple().astContext!!
                astContext.pushRenderedBaseTable(this)
                renderSelf(sqlBuilder, TableImplementor.RenderMode.NORMAL, cte)
                astContext.popRenderedBaseTable()
            } else {
                renderSelf(sqlBuilder, TableImplementor.RenderMode.NORMAL, cte)
            }
            if (!cte) {
                for (childTable in this) {
                    val childOwner = childTable.baseTableOwner
                    if (childOwner != null && childOwner.baseTable.isRecursiveCte) {
                        continue
                    }
                    childTable.renderTo(sqlBuilder, false)
                }
            }
        }
    }

    private fun renderSelf(builder: SqlBuilder, mode: TableImplementor.RenderMode, cte: Boolean) {
        val owner = this.owner
        if (owner is BaseTableImplementor) {
            if (!cte && parent != null) {
                builder.join(joinType)
            }
            renderBaseTableCore(builder, cte)
        } else if (owner is TableImplementor<*>) {
            val tableImplementor = owner as TableImplementor<*>
            val statement = builder.astContext!!.statement
            val filterPredicate: Predicate?
            val tableJoinProp: ImmutableProp? = tableImplementor.joinProp
            if (tableImplementor.isTreated) {
                renderTreatedJoin(builder, tableImplementor, mode)
                filterPredicate = null
            } else if (tableImplementor.isInverse) {
                renderInverseJoin(builder, mode)
                filterPredicate = statement.getFilterPredicate(tableImplementor, builder.astContext!!)
            } else if (tableJoinProp != null || tableImplementor.weakJoinHandle != null) {
                renderJoin(builder, mode)
                filterPredicate = statement.getFilterPredicate(tableImplementor, builder.astContext!!)
            } else if (tableImplementor.isJoinedTypeBranchRoot()) {
                renderJoinedTypeBranchRoot(builder, tableImplementor, mode)
                filterPredicate = null
            } else {
                builder
                    .from()
                    .sql(tableImplementor.immutableType.getTableName(builder.astContext!!.sqlClient.metadataStrategy))
                    .sql(" ")
                    .sqlAlias(this)
                filterPredicate = null
            }
            if (filterPredicate != null) {
                builder.sql(" and ")
                (filterPredicate as Ast).renderTo(builder)
            }
            val mainType = tableImplementor.joinedTypeMainTableType()
            val queryRenderContext = builder.queryRenderContext
            if (mode == TableImplementor.RenderMode.NORMAL) {
                if (mainType != null && queryRenderContext != null) {
                    renderJoinedTypeQueryStageJoins(
                        builder,
                        tableImplementor,
                        mainType,
                        builder.alias(this),
                        builder.astContext!!.sqlClient.metadataStrategy,
                        queryRenderContext.getJoinedTypeBranchTableTypes(tableImplementor),
                        joinedTypeQueryStageJoinType()
                    )
                }
            }
            if (mainType != null &&
                queryRenderContext == null &&
                (mode == TableImplementor.RenderMode.NORMAL ||
                    mode == TableImplementor.RenderMode.DEEPER_JOIN_ONLY)
            ) {
                // Mutation statements are rendered without query analysis,
                // their stage tables are registered in the AST context.
                renderJoinedTypeQueryStageJoins(
                    builder,
                    tableImplementor,
                    mainType,
                    builder.alias(this),
                    builder.astContext!!.sqlClient.metadataStrategy,
                    builder.astContext!!.getJoinedTypeStageTypes(tableImplementor),
                    joinedTypeQueryStageJoinType()
                )
            }
        }
    }

    private fun renderJoinedTypeBranchRoot(
        builder: SqlBuilder,
        tableImplementor: TableImplementor<*>,
        mode: TableImplementor.RenderMode
    ) {
        if (mode != TableImplementor.RenderMode.NORMAL && mode != TableImplementor.RenderMode.FROM_ONLY) {
            throw AssertionError("Internal bug: Illegal render mode for joined type branch root table")
        }
        val strategy = builder.astContext!!.sqlClient.metadataStrategy
        val type = tableImplementor.immutableType
        val inheritanceInfo = type.inheritanceInfo!!
        val rootType = inheritanceInfo.rootType
        val rootAlias = builder.alias(this)
        if (mode == TableImplementor.RenderMode.NORMAL) {
            builder
                .from()
                .sql(rootType.getTableName(strategy))
                .sql(" ")
                .sql(rootAlias)
        } else {
            builder
                .sql(rootType.getTableName(strategy))
                .sql(" ")
                .sql(rootAlias)
        }
        val queryRenderContext = builder.queryRenderContext
        if (queryRenderContext != null) {
            return
        }
        renderJoinImpl(
            builder,
            JoinType.INNER,
            rootAlias,
            this,
            rootType.idProp.getStorage(strategy),
            type.getTableName(strategy),
            joinedTypeBranchAlias(builder),
            type.idProp.getStorage(strategy),
            TableImplementor.RenderMode.NORMAL
        )
        renderJoinedTypeStageJoins(builder, tableImplementor, rootType, rootAlias, strategy)
    }

    private fun renderJoinedTypeQueryStageJoins(
        builder: SqlBuilder,
        tableImplementor: TableImplementor<*>,
        mainType: ImmutableType,
        mainAlias: String,
        strategy: MetadataStrategy,
        requiredStageTypes: Set<ImmutableType>,
        stageJoinType: JoinType
    ) {
        if (requiredStageTypes.isEmpty()) {
            return
        }
        val stageTypes = ArrayList<ImmutableType>()
        var stageType: ImmutableType? = tableImplementor.immutableType
        while (stageType != null) {
            if (stageType !== mainType &&
                stageType.isEntity &&
                requiredStageTypes.contains(stageType)
            ) {
                stageTypes.add(stageType)
            }
            stageType = stageType.primarySuperType
        }
        Collections.reverse(stageTypes)
        for (stageType in stageTypes) {
            renderJoinImpl(
                builder,
                stageJoinType,
                mainAlias,
                this,
                mainType.idProp.getStorage(strategy),
                stageType.getTableName(strategy),
                TableImplementor.joinedTypeStageAlias(builder, tableImplementor, stageType),
                stageType.idProp.getStorage(strategy),
                TableImplementor.RenderMode.NORMAL
            )
        }
    }

    private fun joinedTypeQueryStageJoinType(): JoinType {
        if (parent == null || joinType == JoinType.INNER || joinType == JoinType.RIGHT) {
            return JoinType.INNER
        }
        return JoinType.LEFT
    }

    private fun renderJoinedTypeStageJoins(
        builder: SqlBuilder,
        tableImplementor: TableImplementor<*>,
        rootType: ImmutableType,
        rootAlias: String,
        strategy: MetadataStrategy
    ) {
        val stageAliasMap = builder.astContext!!.getJoinedTypeBranchUpdateStageAliasMap(tableImplementor)
        if (stageAliasMap == null || stageAliasMap.isEmpty()) {
            return
        }
        val type = tableImplementor.immutableType
        for ((stageType, alias) in stageAliasMap) {
            if (stageType === rootType || stageType === type) {
                continue
            }
            renderJoinImpl(
                builder,
                JoinType.INNER,
                rootAlias,
                this,
                rootType.idProp.getStorage(strategy),
                stageType.getTableName(strategy),
                alias,
                stageType.idProp.getStorage(strategy),
                TableImplementor.RenderMode.NORMAL
            )
        }
    }

    private fun renderTreatedJoin(
        builder: SqlBuilder,
        tableImplementor: TableImplementor<*>,
        mode: TableImplementor.RenderMode
    ) {
        if (mode != TableImplementor.RenderMode.NORMAL &&
            mode != TableImplementor.RenderMode.FROM_ONLY &&
            mode != TableImplementor.RenderMode.WHERE_ONLY
        ) {
            throw AssertionError("Internal bug: Illegal render mode for treated table")
        }
        val strategy = builder.astContext!!.sqlClient.metadataStrategy
        val type = tableImplementor.immutableType
        val inheritanceInfo = type.inheritanceInfo!!
        val rootType = inheritanceInfo.rootType
        val parentImplementor = tableImplementor.parent
        val alias = builder.alias(this)
        val parent = this.parent!!
        if (inheritanceInfo.strategy == InheritanceType.JOINED) {
            renderJoinImpl(
                builder,
                joinType,
                builder.alias(parent),
                parent,
                parentImplementor!!.immutableType.idProp.getStorage(strategy),
                type.getTableName(strategy),
                alias,
                type.idProp.getStorage(strategy),
                mode
            )
            if (mode == TableImplementor.RenderMode.NORMAL || mode == TableImplementor.RenderMode.WHERE_ONLY) {
                builder.sql(" and ")
                renderTreatedDiscriminator(builder, inheritanceInfo, type)
            }
            return
        }
        renderJoinImpl(
            builder,
            joinType,
            builder.alias(parent),
            parent,
            parentImplementor!!.immutableType.idProp.getStorage(strategy),
            rootType.getTableName(strategy),
            alias,
            rootType.idProp.getStorage(strategy),
            mode
        )
        if (mode == TableImplementor.RenderMode.NORMAL || mode == TableImplementor.RenderMode.WHERE_ONLY) {
            builder.sql(" and ")
            (tableImplementor.discriminatorPredicate(type) as Ast).renderTo(builder)
        }
    }

    private fun renderTreatedDiscriminator(
        builder: SqlBuilder,
        inheritanceInfo: InheritanceInfo,
        treatedType: ImmutableType
    ) {
        val discriminatorProp = inheritanceInfo.discriminatorProp
        DiscriminatorPredicate.render(
            builder,
            inheritanceRootTable(inheritanceInfo),
            (discriminatorProp.getStorage<SingleColumn>(
                builder.astContext!!.sqlClient.metadataStrategy
            ) as SingleColumn).name,
            discriminatorProp,
            DiscriminatorPredicate.values(inheritanceInfo, treatedType)
        )
    }

    private fun inheritanceRootTable(inheritanceInfo: InheritanceInfo): RealTable {
        val rootType = inheritanceInfo.rootType
        var table: RealTableImpl? = this
        while (table != null) {
            val tableOwner = table.owner
            if (tableOwner is TableImplementor<*> && tableOwner.immutableType === rootType) {
                return table
            }
            table = table.parent
        }
        throw AssertionError(
            "Internal bug: Cannot find inheritance root table \"" +
                rootType +
                "\" for treated table \"" +
                owner +
                "\""
        )
    }

    private fun joinedTypeBranchAlias(builder: SqlBuilder): String =
        TableImplementor.joinedTypeBranchAlias(builder, owner as TableImplementor<*>)

    private fun renderBaseTableCore(builder: SqlBuilder, cte: Boolean) {
        val ctx = builder.astContext!!
        val baseTableImpl = owner as BaseTableImpl
        val aliasOnly = !cte && (owner as BaseTableImplementor).isCte
        val childTables = baseTableChildTablesToRender(ctx, baseTableImpl, cte)
        val p = parent
        val withScope = !cte && p != null &&
            p.owner is TableImplementor<*> &&
            (owner as BaseTableImplementor).recursive == null &&
            childTables.isNotEmpty()
        if (withScope) {
            builder.enter(AbstractSqlBuilder.ScopeType.SUB_QUERY)
        }
        if (aliasOnly) {
            builder.sqlAlias(this)
        } else {
            builder.enter(AbstractSqlBuilder.ScopeType.SUB_QUERY)
            baseTableImpl.renderBaseQueryCore(builder)
            builder.leave()
            if (!baseTableImpl.isCte) {
                builder.sql(" ").sqlAlias(this)
            }
        }
        if (childTables.isNotEmpty()) {
            ctx.pushRenderedBaseTable(null)
            for (childTable in childTables) {
                childTable.renderTo(builder, false)
            }
            ctx.popRenderedBaseTable()
        }
        if (withScope) {
            builder.leave()
        }
        if (owner.parent == null || cte) {
            return
        }
        ctx.pushRenderedBaseTable(null)
        builder.on()
        if (joinPredicate == null) {
            builder.sql("1 = 1")
        } else {
            (joinPredicate as Ast).renderTo(builder)
        }
        ctx.popRenderedBaseTable()
    }

    private fun renderJoin(builder: SqlBuilder, mode: TableImplementor.RenderMode) {
        if (owner !is TableImplementor<*>) {
            return
        }
        val owner = this.owner as TableImpl<*>
        val strategy = builder.astContext!!.sqlClient.metadataStrategy
        val weakJoinHandle = owner.weakJoinHandle
        if (weakJoinHandle != null) {
            if (builder.astContext!!.getTableUsedState(this) != TableUsedState.NONE) {
                builder
                    .join(joinType)
                    .sql(owner.immutableType.getTableName(strategy))
                    .sql(" ")
                    .sqlAlias(this)
                    .on()
                if (joinPredicate == null) {
                    builder.sql("1 = 1")
                } else {
                    (joinPredicate as Ast).renderTo(builder)
                }
            }
            return
        }

        val joinProp = owner.joinProp
        val immutableType = owner.immutableType
        val template = joinProp.sqlTemplate
        if (template is JoinTemplate) {
            renderJoinBySql(builder, template, mode)
            return
        }

        if (joinProp is AssociationProp) {
            if (builder.astContext!!.getTableUsedState(this) == TableUsedState.USED) {
                renderJoinImpl(
                    builder,
                    joinType,
                    parentAlias(builder, joinProp),
                    parent!!,
                    joinProp.getStorage<ColumnDefinition>(strategy),
                    immutableType.getTableName(strategy),
                    builder.alias(this),
                    immutableType.idProp.getStorage(strategy),
                    mode
                )
                renderMiddleTableFilters(
                    joinProp.declaringType.getMiddleTable(strategy),
                    builder.alias(parent!!),
                    builder
                )
            }
            return
        }

        var middleTable: MiddleTable? = null
        if (joinProp.isMiddleTableDefinition) {
            middleTable = joinProp.getStorage<MiddleTable>(strategy)
        }

        if (middleTable != null) {
            renderJoinImpl(
                builder,
                joinType,
                parentAlias(builder, joinProp),
                parent!!,
                owner.parent!!.immutableType.idProp.getStorage(strategy),
                middleTable.tableName,
                builder.middleTableAlias(this)!!,
                middleTable.columnDefinition,
                mode
            )
            renderMiddleTableFilters(
                middleTable,
                builder.middleTableAlias(this),
                builder
            )
            if (builder.astContext!!.getTableUsedState(this) == TableUsedState.USED && (
                    mode == TableImplementor.RenderMode.NORMAL ||
                        mode == TableImplementor.RenderMode.DEEPER_JOIN_ONLY)
            ) {
                renderJoinImpl(
                    builder,
                    joinType,
                    builder.middleTableAlias(this)!!,
                    this,
                    middleTable.targetColumnDefinition,
                    immutableType.getTableName(strategy),
                    builder.alias(this),
                    immutableType.idProp.getStorage(strategy),
                    TableImplementor.RenderMode.NORMAL
                )
            }
        } else if (builder.astContext!!.getTableUsedState(this) == TableUsedState.USED) {
            renderJoinImpl(
                builder,
                joinType,
                parentAlias(builder, joinProp),
                parent!!,
                joinProp.getStorage(strategy),
                immutableType.getTableName(strategy),
                builder.alias(this),
                immutableType.idProp.getStorage(strategy),
                mode
            )
        }
    }

    private fun renderInverseJoin(builder: SqlBuilder, mode: TableImplementor.RenderMode) {
        val owner = this.owner as TableImpl<*>
        val strategy = builder.sqlClient().metadataStrategy
        val immutableType = owner.immutableType
        val joinProp = owner.joinProp
        val template = joinProp.sqlTemplate
        if (template is JoinTemplate) {
            renderJoinBySql(builder, template, mode)
            return
        }

        var middleTable: MiddleTable? = null
        if (joinProp.isMiddleTableDefinition) {
            middleTable = joinProp.getStorage<MiddleTable>(strategy)
        }

        if (middleTable != null) {
            renderJoinImpl(
                builder,
                joinType,
                builder.alias(parent!!),
                parent!!,
                owner.parent!!.immutableType.idProp.getStorage(strategy),
                middleTable.tableName,
                builder.middleTableAlias(this)!!,
                middleTable.targetColumnDefinition,
                mode
            )
            renderMiddleTableFilters(
                middleTable,
                builder.middleTableAlias(this),
                builder
            )
            if (builder.astContext!!.getTableUsedState(this) == TableUsedState.USED && (
                    mode == TableImplementor.RenderMode.NORMAL ||
                        mode == TableImplementor.RenderMode.DEEPER_JOIN_ONLY)
            ) {
                renderJoinImpl(
                    builder,
                    joinType,
                    builder.middleTableAlias(this)!!,
                    this,
                    middleTable.columnDefinition,
                    immutableType.getTableName(strategy),
                    builder.alias(this),
                    immutableType.idProp.getStorage(strategy),
                    TableImplementor.RenderMode.NORMAL
                )
            }
        } else if (isMappedIdBridgeJoin(builder)) {
            val bridge = parent!!
            val bridgeOwner = bridge.owner as TableImpl<*>
            renderJoinImpl(
                builder,
                joinType,
                builder.alias(bridge.parent!!),
                bridge.parent!!,
                bridgeOwner.joinProp.getStorage(strategy),
                immutableType.getTableName(strategy),
                builder.alias(this),
                joinProp.getStorage(strategy),
                mode
            )
        } else { // One-to-many join cannot be optimized by "used"
            renderJoinImpl(
                builder,
                joinType,
                builder.alias(parent!!),
                parent!!,
                owner.parent!!.immutableType.idProp.getStorage(strategy),
                immutableType.getTableName(strategy),
                builder.alias(this),
                joinProp.getStorage(strategy),
                mode
            )
        }
    }

    private fun isMappedIdBridgeJoin(builder: SqlBuilder): Boolean {
        val p = parent
        if (p == null || p.parent == null) {
            return false
        }
        if (builder.astContext!!.getTableUsedState(p) != TableUsedState.ID_ONLY) {
            return false
        }
        return p.isOptimizableBridgeTo(this, builder.astContext!!)
    }

    private fun renderJoinBySql(
        builder: SqlBuilder,
        joinTemplate: JoinTemplate,
        mode: TableImplementor.RenderMode
    ) {
        val owner = this.owner as TableImpl<*>
        if (builder.astContext!!.getTableUsedState(this) != TableUsedState.NONE) {
            val immutableType = owner.immutableType
            val strategy = builder.astContext!!.sqlClient.metadataStrategy
            when (mode) {
                TableImplementor.RenderMode.NORMAL -> builder
                    .join(joinType)
                    .sql(immutableType.getTableName(strategy))
                    .sql(" ")
                    .sqlAlias(this)
                    .on()
                TableImplementor.RenderMode.FROM_ONLY -> builder
                    .sql(immutableType.getTableName(strategy))
                    .sql(" ")
                    .sqlAlias(this)
                else -> {}
            }
            if (mode == TableImplementor.RenderMode.NORMAL || mode == TableImplementor.RenderMode.WHERE_ONLY) {
                if (owner.isInverse) {
                    builder.sql(joinTemplate.toSql(builder.alias(this), builder.alias(parent!!)))
                } else {
                    builder.sql(joinTemplate.toSql(parentAlias(builder, owner.joinProp), builder.alias(this)))
                }
            }
        }
    }

    private fun parentAlias(builder: SqlBuilder, joinProp: ImmutableProp?): String {
        val parent = this.parent
        val parentOwner = parent?.owner
        if (parentOwner is TableImplementor<*> && joinProp != null) {
            val parentImplementor = parentOwner as TableImplementor<*>
            val rootAlias = builder.astContext!!.getJoinedTypeBranchUpdateRootAlias(parentImplementor)
            if (rootAlias != null && parentImplementor.isRootTableProp(joinProp)) {
                return rootAlias
            }
            val branchAlias = TableImplementor.joinedTypeBranchForeignKeyAlias(builder, parentImplementor, joinProp)
            if (branchAlias != null) {
                return branchAlias
            }
        }
        return builder.alias(parent!!)
    }

    private fun renderJoinImpl(
        builder: SqlBuilder,
        joinType: JoinType,
        previousAlias: String,
        previousTable: RealTable,
        previousDefinition: ColumnDefinition,
        newTableName: String,
        newAlias: String,
        newDefinition: ColumnDefinition,
        mode: TableImplementor.RenderMode
    ) {
        if (mode != TableImplementor.RenderMode.NORMAL && joinType != JoinType.INNER) {
            throw AssertionError("Internal bug: outer join cannot be accepted by abnormal render mode")
        }
        when (mode) {
            TableImplementor.RenderMode.NORMAL -> builder
                .join(joinType)
                .sql(newTableName)
                .sql(" ")
                .sql(newAlias)
                .on()
            TableImplementor.RenderMode.FROM_ONLY -> builder
                .sql(newTableName)
                .sql(" ")
                .sql(newAlias)
            else -> {}
        }
        if (mode == TableImplementor.RenderMode.NORMAL || mode == TableImplementor.RenderMode.WHERE_ONLY) {
            var readSupport: BaseQueryReadSupport? = null
            var baseTableOwner: BaseTableOwner? = null
            val queryRenderContext = builder.queryRenderContext
            if (owner is TableImplementor<*>) {
                val tableImplementor = owner as TableImplementor<*>
                baseTableOwner = tableImplementor.baseTableOwner
                if (baseTableOwner != null && queryRenderContext != null) {
                    readSupport = queryRenderContext.getBaseQueryReadSupport()
                }
            }
            val size = previousDefinition.size()
            builder.enter(AbstractSqlBuilder.ScopeType.AND)
            for (i in 0 until size) {
                builder.separator()
                val read = if (readSupport != null) {
                    readSupport.column(baseTableOwner, previousTable, previousDefinition.name(i), false)
                } else {
                    null
                }
                if (read != null) {
                    renderBaseQueryRead(builder, read, 0)
                } else {
                    builder
                        .sql(previousAlias)
                        .sql(".")
                        .sql(previousDefinition.name(i))
                }
                builder
                    .sql(" = ")
                    .sql(newAlias)
                    .sql(".")
                    .sql(newDefinition.name(i))
            }
            builder.leave()
        }
    }

    private fun renderMiddleTableFilters(
        middleTable: MiddleTable,
        middleAlias: String?,
        builder: SqlBuilder
    ) {
        val owner = this.owner as TableImpl<*>
        val joinProp = owner.joinProp
        val deletedInfo = middleTable.logicalDeletedInfo
        val sqlClient = builder.astContext!!.sqlClient
        if (deletedInfo != null &&
            sqlClient.filters.getBehavior(joinProp) != LogicalDeletedBehavior.IGNORED
        ) {
            builder.sql(" and ")
            JoinTableFilters.render(sqlClient.filters.getBehavior(joinProp), deletedInfo, middleAlias, builder)
        }
        val filterInfo = middleTable.filterInfo
        if (filterInfo != null) {
            builder.sql(" and ")
            JoinTableFilters.render(filterInfo, middleAlias, builder)
        }
    }

    override fun renderSelection(
        prop: ImmutableProp,
        rawId: Boolean,
        builder: AbstractSqlBuilder<*>,
        optionalDefinition: ColumnDefinition?,
        withPrefix: Boolean,
        asBlock: Function<Int, String>?,
        idViewAllowed: Boolean
    ) {
        val owner = this.owner as TableImpl<*>
        val joinProp: ImmutableProp? = owner.joinProp
        val queryRenderContext = builder.queryRenderContext
        val baseTableOwner = owner.baseTableOwner
        val readSupport =
            if (queryRenderContext != null &&
                queryRenderContext.getBaseQueryReadSupport().canReadSelection(
                    baseTableOwner,
                    this,
                    prop,
                    owner.joinProp,
                    rawId,
                    idViewAllowed,
                    builder.sqlClient()
                )
            ) {
                queryRenderContext.getBaseQueryReadSupport()
            } else {
                null
            }
        val rawIdSelection = prop.isId &&
            joinProp != null &&
            joinProp.sqlTemplate !is JoinTemplate &&
            (rawId || idViewAllowed && TableUtils.isRawIdAllowed(owner, builder.sqlClient()))
        val strategy = builder.sqlClient().metadataStrategy
        if (!(rawIdSelection && !owner.isInverse) &&
            readSupport == null &&
            (owner.joinedTypeMainTableType() != null ||
                joinProp == null && owner.isJoinedTypeBranchRoot() && owner.isTreated)
        ) {
            renderJoinedTypeBranchSelection(
                prop,
                builder,
                optionalDefinition,
                withPrefix,
                asBlock,
                strategy
            )
            return
        }
        if (rawIdSelection) {
            val activeJoinProp = joinProp!!
            val middleTable: MiddleTable? =
                if (activeJoinProp.isMiddleTableDefinition) {
                    activeJoinProp.getStorage(strategy)
                } else {
                    null
                }
            val isInverse = owner.isInverse
            if (middleTable != null) {
                if (optionalDefinition == null) {
                    val middleAlias = if (withPrefix) builder.assertSimple().middleTableAlias(this) else null
                    if (isInverse) {
                        builder.definition(
                            middleAlias,
                            middleTable.columnDefinition,
                            asBlock
                        )
                    } else {
                        builder.definition(
                            middleAlias,
                            middleTable.targetColumnDefinition,
                            asBlock
                        )
                    }
                } else {
                    val fullDefinition = prop.getStorage<ColumnDefinition>(strategy)
                    val parentDefinition = if (isInverse) {
                        middleTable.columnDefinition
                    } else {
                        middleTable.targetColumnDefinition
                    }
                    val size = optionalDefinition.size()
                    for (i in 0 until size) {
                        if (i != 0) {
                            builder.sql(", ")
                        }
                        val index = fullDefinition.index(optionalDefinition.name(i))
                        val parentColumnName = parentDefinition.name(index)
                        if (withPrefix) {
                            builder.sql(builder.assertSimple().middleTableAlias(this)!!).sql(".")
                        }
                        builder.sql(parentColumnName)
                        if (asBlock != null) {
                            builder.sql(" ").sql(asBlock.apply(i))
                        }
                    }
                }
                return
            }
            if (!isInverse) {
                val p = parent
                val branchSourceAlias =
                    if (p != null && p.owner is TableImplementor<*>) {
                        TableImplementor.joinedTypeBranchForeignKeyAlias(
                            builder,
                            p.owner as TableImplementor<*>,
                            activeJoinProp
                        )
                    } else {
                        null
                    }
                if (optionalDefinition == null) {
                    if (branchSourceAlias != null) {
                        builder.definition(
                            if (withPrefix) branchSourceAlias else null,
                            activeJoinProp.getStorage(strategy),
                            asBlock
                        )
                    } else {
                        renderDefinition(
                            builder,
                            parent!!,
                            activeJoinProp.getStorage(strategy),
                            true,
                            withPrefix,
                            asBlock,
                            readSupport,
                            baseTableOwner
                        )
                    }
                } else {
                    val fullDefinition = prop.getStorage<ColumnDefinition>(strategy)
                    val parentDefinition = activeJoinProp.getStorage<ColumnDefinition>(strategy)
                    val size = optionalDefinition.size()
                    for (i in 0 until size) {
                        if (i != 0) {
                            builder.sql(", ")
                        }
                        val index = fullDefinition.index(optionalDefinition.name(i))
                        val parentColumnName = parentDefinition.name(index)
                        if (branchSourceAlias != null) {
                            if (withPrefix) {
                                builder.sql(branchSourceAlias).sql(".")
                            }
                            builder.sql(parentColumnName)
                        } else {
                            renderColumn(
                                builder,
                                parent!!,
                                parentColumnName,
                                true,
                                withPrefix,
                                readSupport,
                                baseTableOwner
                            )
                        }
                        if (asBlock != null) {
                            builder.sql(" ").sql(asBlock.apply(i))
                        }
                    }
                }
                return
            }
        }
        val template = prop.sqlTemplate
        if (template is FormulaTemplate) {
            builder.sql(template.toSql(builder.assertSimple().alias(this)))
            if (asBlock != null) {
                builder.sql(" ").sql(asBlock.apply(0))
            }
        } else {
            val definition = optionalDefinition ?: prop.getStorage<ColumnDefinition>(strategy)
            renderDefinition(
                builder,
                this,
                definition,
                false,
                withPrefix,
                asBlock,
                readSupport,
                baseTableOwner
            )
        }
    }

    private fun renderJoinedTypeBranchSelection(
        prop: ImmutableProp,
        builder: AbstractSqlBuilder<*>,
        optionalDefinition: ColumnDefinition?,
        withPrefix: Boolean,
        asBlock: Function<Int, String>?,
        strategy: MetadataStrategy
    ) {
        val owner = this.owner as TableImpl<*>
        val rootProp = owner.isRootTableProp(prop)
        val mainType = owner.joinedTypeMainTableType()
        val stageType = if (mainType != null) owner.joinedTypeTableType(prop) else null
        val mainProp = stageType === mainType
        val template = prop.sqlTemplate
        val updateTarget = builder.astContext!!.isJoinedTypeBranchUpdateTarget(owner)
        val updateRootAlias = builder.astContext!!.getJoinedTypeBranchUpdateRootAlias(owner)
        if (updateTarget && !owner.isTreated) {
            if (rootProp && updateRootAlias == null) {
                throw AssertionError(
                    "Internal bug: Root alias is not prepared for joined type branch update"
                )
            }
            renderJoinedTypeBranchUpdateSelection(
                prop,
                builder,
                optionalDefinition,
                withPrefix,
                asBlock,
                strategy,
                rootProp,
                updateRootAlias
            )
            return
        }
        if (owner.isTreated) {
            val sourceTable = if (rootProp) parent!! else this
            if (template is FormulaTemplate) {
                builder.sql(template.toSql(builder.assertSimple().alias(sourceTable)))
                if (asBlock != null) {
                    builder.sql(" ").sql(asBlock.apply(0))
                }
                return
            }
            renderDefinition(
                builder,
                sourceTable,
                optionalDefinition ?: prop.getStorage<ColumnDefinition>(strategy),
                false,
                withPrefix,
                asBlock,
                null,
                null
            )
            return
        }
        if (template is FormulaTemplate) {
            val alias = if (mainProp) {
                builder.assertSimple().alias(this)
            } else {
                TableImplementor.joinedTypeStageAlias(builder.assertSimple(), owner, stageType!!)
            }
            builder.sql(template.toSql(alias))
            if (asBlock != null) {
                builder.sql(" ").sql(asBlock.apply(0))
            }
            return
        }
        val definition = optionalDefinition ?: prop.getStorage<ColumnDefinition>(strategy)
        if (mainProp) {
            renderDefinition(
                builder,
                this,
                definition,
                false,
                withPrefix,
                asBlock,
                null,
                null
            )
        } else {
            renderJoinedTypeBranchDefinition(
                builder,
                TableImplementor.joinedTypeStageAlias(builder.assertSimple(), owner, stageType!!),
                definition,
                withPrefix,
                asBlock
            )
        }
    }

    private fun renderJoinedTypeBranchUpdateSelection(
        prop: ImmutableProp,
        builder: AbstractSqlBuilder<*>,
        optionalDefinition: ColumnDefinition?,
        withPrefix: Boolean,
        asBlock: Function<Int, String>?,
        strategy: MetadataStrategy,
        rootProp: Boolean,
        rootAlias: String?
    ) {
        val template = prop.sqlTemplate
        val alias = if (rootProp) rootAlias!! else builder.assertSimple().alias(this)
        if (template is FormulaTemplate) {
            builder.sql(template.toSql(alias))
            if (asBlock != null) {
                builder.sql(" ").sql(asBlock.apply(0))
            }
            return
        }
        val definition = optionalDefinition ?: prop.getStorage<ColumnDefinition>(strategy)
        renderDefinition(builder, alias, definition, withPrefix, asBlock)
    }

    private fun renderDefinition(
        builder: AbstractSqlBuilder<*>,
        alias: String,
        definition: ColumnDefinition,
        withPrefix: Boolean,
        asBlock: Function<Int, String>?
    ) {
        val size = definition.size()
        for (i in 0 until size) {
            if (i != 0) {
                builder.sql(", ")
            }
            if (withPrefix) {
                builder.sql(alias).sql(".")
            }
            builder.sql(definition.name(i))
            if (asBlock != null) {
                builder.sql(" ").sql(asBlock.apply(i))
            }
        }
    }

    private fun renderJoinedTypeBranchDefinition(
        builder: AbstractSqlBuilder<*>,
        alias: String,
        definition: ColumnDefinition,
        withPrefix: Boolean,
        asBlock: Function<Int, String>?
    ) {
        val size = definition.size()
        for (i in 0 until size) {
            if (i != 0) {
                builder.sql(", ")
            }
            if (withPrefix) {
                builder.sql(alias).sql(".")
            }
            builder.sql(definition.name(i))
            if (asBlock != null) {
                builder.sql(" ").sql(asBlock.apply(i))
            }
        }
    }

    override fun renderColumn(
        builder: AbstractSqlBuilder<*>,
        columnName: String,
        foreignKeyInBaseQuery: Boolean,
        readSupport: BaseQueryReadSupport?,
        baseTableOwner: BaseTableOwner?
    ) {
        renderColumn(builder, this, columnName, foreignKeyInBaseQuery, true, readSupport, baseTableOwner)
    }

    override fun renderDefinition(
        builder: AbstractSqlBuilder<*>,
        definition: ColumnDefinition,
        foreignKeyInBaseQuery: Boolean,
        readSupport: BaseQueryReadSupport?,
        baseTableOwner: BaseTableOwner?
    ) {
        renderDefinition(builder, this, definition, foreignKeyInBaseQuery, true, null, readSupport, baseTableOwner)
    }

    private fun renderDefinition(
        builder: AbstractSqlBuilder<*>,
        table: RealTableImpl,
        definition: ColumnDefinition,
        foreignKeyInBaseQuery: Boolean,
        withPrefix: Boolean,
        asBlock: Function<Int, String>?,
        readSupport: BaseQueryReadSupport?,
        baseTableOwner: BaseTableOwner?
    ) {
        val size = definition.size()
        for (i in 0 until size) {
            if (i != 0) {
                builder.sql(", ")
            }
            renderColumn(
                builder,
                table,
                definition.name(i),
                foreignKeyInBaseQuery,
                withPrefix,
                readSupport,
                baseTableOwner
            )
            if (asBlock != null) {
                builder.sql(" ").sql(asBlock.apply(i))
            }
        }
    }

    private fun renderColumn(
        builder: AbstractSqlBuilder<*>,
        table: RealTableImpl,
        columnName: String,
        foreignKeyInBaseQuery: Boolean,
        withPrefix: Boolean,
        readSupport: BaseQueryReadSupport?,
        baseTableOwner: BaseTableOwner?
    ) {
        val mapping = mappedIdParentColumn(builder, table, columnName)
        if (mapping != null) {
            renderColumn(
                builder,
                mapping.table,
                mapping.columnName,
                foreignKeyInBaseQuery,
                withPrefix,
                readSupport,
                baseTableOwner
            )
            return
        }
        val read = if (withPrefix && readSupport != null) {
            readSupport.column(baseTableOwner, table, columnName, foreignKeyInBaseQuery)
        } else {
            null
        }
        if (read != null) {
            renderBaseQueryRead(builder, read, 0)
        } else {
            if (withPrefix) {
                builder.sql(builder.assertSimple().alias(table)).sql(".")
            }
            builder.sql(columnName)
        }
    }

    private fun renderBaseQueryRead(builder: AbstractSqlBuilder<*>, read: BaseQueryRead, index: Int) {
        builder
            .sql(builder.assertSimple().alias(read.realBaseTable))
            .sql(".c")
            .sql(Integer.toString(read.index(index)))
    }

    private fun mappedIdParentColumn(
        builder: AbstractSqlBuilder<*>,
        table: RealTableImpl,
        columnName: String
    ): ColumnMapping? {
        if (table.parent == null ||
            builder.astContext!!.getTableUsedState(table) == TableUsedState.USED ||
            !table.isMappedIdColumnSource(builder.astContext!!)
        ) {
            return null
        }
        val tableOwner = table.owner as TableImpl<*>
        val joinProp = tableOwner.joinProp
        val strategy = builder.sqlClient().metadataStrategy
        val idDefinition = tableOwner.immutableType.idProp.getStorage<ColumnDefinition>(strategy)
        val index = idDefinition.index(columnName)
        if (index == -1) {
            return null
        }
        val parentDefinition = joinProp.getStorage<ColumnDefinition>(strategy)
        return ColumnMapping(table.parent, parentDefinition.name(index))
    }

    override fun toString(): String {
        val builder = StringBuilder()
        builder.append("RealTable{")
            .append("identity=").append(System.identityHashCode(this))
            .append(", owner=").append(owner)
        if ("" != key.joinName && key.weakJoinHandle != null) {
            builder.append(", key=").append(key)
        }
        if (joinType != JoinType.INNER) {
            builder.append(", joinType=").append(joinType)
        }
        builder.append('}')
        return builder.toString()
    }

    private class ColumnMapping(val table: RealTableImpl, val columnName: String)

    companion object {

        private fun lessThan(a: RealTable, b: RealTable): Boolean =
            (a as RealTableImpl).owner.order < (b as RealTableImpl).owner.order

        private fun baseTableChildTablesToRender(
            ctx: AstContext,
            baseTable: BaseTableImpl,
            cte: Boolean
        ): List<RealTable> {
            if (cte) {
                return Collections.emptyList()
            }
            var childTables: MutableList<RealTable>? = null
            for (selection in baseTable.selections) {
                if (selection !is Table<*>) {
                    continue
                }
                val table = TableProxies.resolve(selection, ctx)
                val baseTableOwner = table.baseTableOwner
                if (baseTableOwner == null || baseTableOwner.baseTable !== baseTable.toSymbol()) {
                    continue
                }
                for (childTable in table.realTable(ctx)) {
                    if (ctx.getTableUsedState(childTable) != TableUsedState.NONE) {
                        if (childTables == null) {
                            childTables = ArrayList()
                        }
                        childTables.add(childTable)
                    }
                }
            }
            return childTables ?: Collections.emptyList()
        }
    }
}
