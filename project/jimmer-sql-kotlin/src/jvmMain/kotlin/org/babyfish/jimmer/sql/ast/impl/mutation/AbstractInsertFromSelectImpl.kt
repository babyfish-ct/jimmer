package org.babyfish.jimmer.sql.ast.impl.mutation

import org.babyfish.jimmer.ImmutableObjects
import org.babyfish.jimmer.impl.util.Classes
import org.babyfish.jimmer.meta.EmbeddedLevel
import org.babyfish.jimmer.meta.ImmutableProp
import org.babyfish.jimmer.meta.ImmutableType
import org.babyfish.jimmer.meta.InheritanceInfo
import org.babyfish.jimmer.meta.LogicalDeletedInfo
import org.babyfish.jimmer.meta.TargetLevel
import org.babyfish.jimmer.meta.spi.ImmutableTypeImplementor
import org.babyfish.jimmer.runtime.DraftSpi
import org.babyfish.jimmer.runtime.ImmutableSpi
import org.babyfish.jimmer.runtime.Internal
import org.babyfish.jimmer.sql.Associations
import org.babyfish.jimmer.sql.InheritanceType
import org.babyfish.jimmer.sql.KeyUniqueConstraint
import org.babyfish.jimmer.sql.association.meta.AssociationType
import org.babyfish.jimmer.sql.ast.Expression
import org.babyfish.jimmer.sql.ast.Predicate
import org.babyfish.jimmer.sql.ast.PropExpression
import org.babyfish.jimmer.sql.ast.Selection
import org.babyfish.jimmer.sql.ast.SelectionExecutable
import org.babyfish.jimmer.sql.ast.impl.AbstractExpression
import org.babyfish.jimmer.sql.ast.impl.AbstractMutableStatementImpl
import org.babyfish.jimmer.sql.ast.impl.AbstractPredicate
import org.babyfish.jimmer.sql.ast.impl.Ast
import org.babyfish.jimmer.sql.ast.impl.AstContext
import org.babyfish.jimmer.sql.ast.impl.AstVisitor
import org.babyfish.jimmer.sql.ast.impl.ExpressionImplementor
import org.babyfish.jimmer.sql.ast.impl.Literals
import org.babyfish.jimmer.sql.ast.impl.PredicateImplementor
import org.babyfish.jimmer.sql.ast.impl.base.BaseTableImplementor
import org.babyfish.jimmer.sql.ast.impl.base.BaseTableOwner
import org.babyfish.jimmer.sql.ast.impl.base.BaseTableProxies
import org.babyfish.jimmer.sql.ast.impl.base.BaseTableSymbol
import org.babyfish.jimmer.sql.ast.impl.query.ConfigurableBaseQueryImpl
import org.babyfish.jimmer.sql.ast.impl.query.FilterLevel
import org.babyfish.jimmer.sql.ast.impl.query.MergedBaseQueryImpl
import org.babyfish.jimmer.sql.ast.impl.query.MutableRootQueryImpl
import org.babyfish.jimmer.sql.ast.impl.query.MutationQueryAnalyzer
import org.babyfish.jimmer.sql.ast.impl.query.TypedBaseQueryImplementor
import org.babyfish.jimmer.sql.ast.impl.query.TypedQueryImplementor
import org.babyfish.jimmer.sql.ast.impl.render.AbstractSqlBuilder
import org.babyfish.jimmer.sql.ast.impl.table.RealTable
import org.babyfish.jimmer.sql.ast.impl.table.StatementContext
import org.babyfish.jimmer.sql.ast.impl.table.TableImplementor
import org.babyfish.jimmer.sql.ast.impl.table.TableLikeImplementor
import org.babyfish.jimmer.sql.ast.impl.table.TableProxies
import org.babyfish.jimmer.sql.ast.impl.value.PropertyGetter
import org.babyfish.jimmer.sql.ast.impl.value.ValueGetter
import org.babyfish.jimmer.sql.ast.mutation.QueryReason
import org.babyfish.jimmer.sql.ast.mutation.SaveAssignmentExpression
import org.babyfish.jimmer.sql.ast.mutation.SaveMode
import org.babyfish.jimmer.sql.ast.mutation.SimpleEntitySaveCommand
import org.babyfish.jimmer.sql.ast.mutation.UpdateCondition
import org.babyfish.jimmer.sql.ast.mutation.UpsertMask
import org.babyfish.jimmer.sql.ast.mutation.ValueExpressionFactory
import org.babyfish.jimmer.sql.ast.mutation.VersionMode
import org.babyfish.jimmer.sql.ast.query.selectable.ReturningSelectable
import org.babyfish.jimmer.sql.ast.table.BaseTable
import org.babyfish.jimmer.sql.ast.table.Table
import org.babyfish.jimmer.sql.ast.table.spi.AbstractTypedTable
import org.babyfish.jimmer.sql.ast.table.spi.PropExpressionImplementor
import org.babyfish.jimmer.sql.ast.table.spi.TableLike
import org.babyfish.jimmer.sql.ast.table.spi.TableProxy
import org.babyfish.jimmer.sql.ast.tuple.Tuple2
import org.babyfish.jimmer.sql.ast.tuple.Tuple3
import org.babyfish.jimmer.sql.ast.tuple.Tuple4
import org.babyfish.jimmer.sql.ast.tuple.Tuple5
import org.babyfish.jimmer.sql.ast.tuple.Tuple6
import org.babyfish.jimmer.sql.ast.tuple.Tuple7
import org.babyfish.jimmer.sql.ast.tuple.Tuple8
import org.babyfish.jimmer.sql.ast.tuple.Tuple9
import org.babyfish.jimmer.sql.dialect.Dialect
import org.babyfish.jimmer.sql.dialect.InsertFromSelectContext
import org.babyfish.jimmer.sql.dialect.InsertFromSelectMode
import org.babyfish.jimmer.sql.dialect.InsertFromSelectRenderer
import org.babyfish.jimmer.sql.event.TriggerType
import org.babyfish.jimmer.sql.exception.ExecutionException
import org.babyfish.jimmer.sql.fetcher.Fetcher
import org.babyfish.jimmer.sql.fetcher.IdOnlyFetchType
import org.babyfish.jimmer.sql.fetcher.impl.FetcherImpl
import org.babyfish.jimmer.sql.meta.ColumnDefinition
import org.babyfish.jimmer.sql.meta.EmbeddedColumns
import org.babyfish.jimmer.sql.meta.MetadataStrategy
import org.babyfish.jimmer.sql.meta.Storage
import org.babyfish.jimmer.sql.meta.impl.IdentityIdGenerator
import org.babyfish.jimmer.sql.meta.impl.SequenceIdGenerator
import org.babyfish.jimmer.sql.runtime.ExecutionPurpose
import org.babyfish.jimmer.sql.runtime.JSqlClientImplementor
import org.babyfish.jimmer.sql.runtime.Selectors
import org.babyfish.jimmer.sql.runtime.SqlBuilder
import org.babyfish.jimmer.sql.runtime.TableUsedState
import org.babyfish.jimmer.sql.runtime.TupleCreator
import org.babyfish.jimmer.sql.runtime.TupleMapper
import java.sql.Connection
import java.util.ArrayList
import java.util.Arrays
import java.util.Collections
import java.util.HashMap
import java.util.HashSet
import java.util.IdentityHashMap
import java.util.LinkedHashMap
import java.util.LinkedHashSet
import java.util.Locale
import java.util.Objects
import java.util.StringJoiner
import java.util.stream.Stream

abstract class AbstractInsertFromSelectImpl<S : TableLike<*>> :
    AbstractMutableStatementImpl,
    ReturningSelectable {

    enum class Role {
        KEY,
        INSERT,
        UPDATE,
        MERGE
    }

    val source: S

    val sourceQuery: MutableRootQueryImpl<BaseTable>

    val sourceTable: TableLikeImplementor<*>

    val sourceSymbol: BaseTableSymbol

    val sourceAst: TypedBaseQueryImplementor<*>

    override val context: StatementContext =
        StatementContext(ExecutionPurpose.UPDATE)

    val assignments: LinkedHashMap<Target, Assignment> = LinkedHashMap()

    val updatePredicates: MutableList<Predicate> = ArrayList()

    private var discriminatorUpdatePredicate: Predicate? = null

    private var implicitAssignmentsAdded: Boolean = false

    private var materializedIdRequired: Boolean = false

    private var implicitSequenceIdTarget: Target? = null

    private var materializedPlan: Boolean = false

    private var materializedSourceExpressions: List<Expression<*>> = Collections.emptyList()

    private val analysisAst: TypedQueryImplementor = AnalysisAst()

    constructor(
        sqlClient: JSqlClientImplementor,
        target: TableProxy<*>,
        source: S?
    ) : super(sqlClient, MutationQuerySupport.requireMutationTarget(target)) {
        this.source = Objects.requireNonNull(source, "source cannot be null")!!
        val rawSource = BaseTableProxies.resolve(this.source)
        if (rawSource !is BaseTableSymbol) {
            throw IllegalArgumentException("source must be a typed base-table symbol")
        }
        sourceSymbol = rawSource
        val configurableSource = rawSource.query
        val mergedSource = MergedBaseQueryImpl.from(configurableSource)
        val ast: TypedBaseQueryImplementor<*> = if (mergedSource != null) mergedSource else configurableSource
        sourceAst = ast
        sourceQuery = MutableRootQueryImpl<BaseTable>(
            sqlClient,
            rawSource,
            ExecutionPurpose.UPDATE,
            FilterLevel.DEFAULT
        )
        sourceTable = sourceQuery.tableLikeImplementor!!
        validateTargetType()
    }

    constructor(
        sqlClient: JSqlClientImplementor,
        targetType: ImmutableType,
        source: S?
    ) : super(sqlClient, targetType) {
        this.source = Objects.requireNonNull(source, "source cannot be null")!!
        val rawSource = BaseTableProxies.resolve(this.source)
        if (rawSource !is BaseTableSymbol) {
            throw IllegalArgumentException("source must be a typed base-table symbol")
        }
        sourceSymbol = rawSource
        val configurableSource = rawSource.query
        val mergedSource = MergedBaseQueryImpl.from(configurableSource)
        val ast: TypedBaseQueryImplementor<*> = if (mergedSource != null) mergedSource else configurableSource
        sourceAst = ast
        sourceQuery = MutableRootQueryImpl<BaseTable>(
            sqlClient,
            rawSource,
            ExecutionPurpose.UPDATE,
            FilterLevel.DEFAULT
        )
        sourceTable = sourceQuery.tableLikeImplementor!!
        validateTargetType()
    }

    val targetTableImplementor: TableImplementor<*>
        get() = tableLikeImplementor as TableImplementor<*>

    private fun validateTargetType() {
        val type = this.type
        val inheritanceInfo = type.inheritanceInfo
        if (inheritanceInfo != null && inheritanceInfo.strategy == InheritanceType.JOINED) {
            throw IllegalArgumentException(
                "Insert/upsert from select does not support joined-inheritance target type \"" +
                    type + "\""
            )
        }
    }

    override val parent: AbstractMutableStatementImpl?
        get() = null

    fun <T> addAssignment(
        targetExpression: PropExpression<T>,
        insertSource: Expression<T>?,
        updateExpression: Expression<T>?,
        role: Role
    ) {
        validateMutable()
        if (role == Role.UPDATE) {
            Objects.requireNonNull(updateExpression, "update expression cannot be null")
        } else {
            Objects.requireNonNull(insertSource, "source expression cannot be null")
        }
        val target = Target.of(targetExpression, sqlClient.metadataStrategy)
        validateTarget(target)
        if (role == Role.UPDATE && (target.definition!!.size() != 1 || target.prop.isId ||
                target.prop.isLogicalDeleted || target.prop.isDiscriminator)) {
            throw IllegalArgumentException("The property \"" + targetExpression + "\" cannot be an update-only target")
        }
        if (insertSource != null) {
            Literals.bind(insertSource, targetExpression)
            validateAssignmentType(targetExpression, insertSource)
        }
        if (updateExpression != null) {
            Literals.bind(updateExpression, targetExpression)
            validateAssignmentType(targetExpression, updateExpression)
        }
        val assignment = Assignment(target, insertSource, updateExpression, role)
        if (assignments.putIfAbsent(target, assignment) != null) {
            throw IllegalStateException(
                "The target property \"" + target.prop + "\" cannot be assigned more than once"
            )
        }
        validateNoOverlappingColumns(target)
    }

    private fun validateAssignmentType(
        target: PropExpression<*>,
        source: Expression<*>
    ) {
        val targetType = Classes.boxTypeOf((target as ExpressionImplementor<*>).type)
        val sourceType = Classes.boxTypeOf((source as ExpressionImplementor<*>).type)
        if (!targetType.isAssignableFrom(sourceType)) {
            throw IllegalArgumentException(
                "The source expression type \"" + sourceType.name +
                    "\" is incompatible with target expression type \"" +
                    targetType.name + "\""
            )
        }
    }

    private fun validateTarget(target: Target) {
        if (!AbstractTypedTable.__refEquals(getTable<TableLike<*>>(), target.table)) {
            throw IllegalArgumentException(
                "The assignment target \"" + target.expr + "\" does not belong to the mutation target"
            )
        }
        if (!target.prop.isColumnDefinition) {
            throw IllegalArgumentException(
                "The assignment target property \"" + target.prop + "\" is not backed by physical columns"
            )
        }
    }

    private fun validateNoOverlappingColumns(target: Target) {
        val newNames = target.columnNames(sqlClient.metadataStrategy)
        for (oldTarget in assignments.keys) {
            if (oldTarget === target) {
                continue
            }
            val names = oldTarget.columnNames(sqlClient.metadataStrategy)
            for (name in newNames) {
                if (names.contains(name)) {
                    assignments.remove(target)
                    throw IllegalStateException(
                        "The physical target column \"" + name + "\" cannot be assigned more than once"
                    )
                }
            }
        }
    }

    fun addUpdatePredicates(vararg predicates: Predicate?) {
        validateMutable()
        for (predicate in predicates) {
            if (predicate != null) {
                updatePredicates.add(predicate)
            }
        }
    }

    open fun execute(con: Connection?): Int? =
        sqlClient.connectionManager.execute(con) { executeCount(it) }

    private fun executeCount(con: Connection): Int {
        val builder = prepareBuilder(null)
        if (materializedPlan) {
            return executeMaterialized<Any>(con, builder, null, null).affectedRowCount
        }
        renderMutation(builder, null)
        val sql = builder.build()
        return sqlClient.executor.execute(
            org.babyfish.jimmer.sql.runtime.Executor.Args(
                sqlClient,
                con,
                sql._1,
                sql._2,
                sql._3,
                ExecutionPurpose.command(QueryReason.NONE),
                null,
                null
            ) { stmt, _ -> stmt.executeUpdate() }
        )
    }

    private fun <R> executeReturning(
        con: Connection,
        selections: List<Selection<*>>,
        tupleCreator: TupleCreator<R>?
    ): List<R> {
        val builder = prepareBuilder(selections)
        if (materializedPlan) {
            return executeMaterialized(con, builder, selections, tupleCreator).rows
        }
        renderMutation(builder, selections)
        val sql = builder.build()
        return Selectors.select(
            sqlClient,
            con,
            sql._1,
            sql._2,
            sql._3,
            selections,
            tupleCreator,
            ExecutionPurpose.command(QueryReason.NONE)
        )
    }

    private fun prepareBuilder(returningSelections: List<Selection<*>>?): SqlBuilder {
        validateCommand(returningSelections)
        materializedPlan = isMaterializedExecutionRequired(returningSelections)
        if (materializedPlan && implicitSequenceIdTarget != null) {
            assignments.remove(implicitSequenceIdTarget)
            implicitSequenceIdTarget = null
        }
        materializedSourceExpressions = if (materializedPlan) {
            collectMaterializedSourceExpressions()
        } else {
            Collections.emptyList()
        }
        val astContext = AstContext(sqlClient)
        val builder = SqlBuilder(astContext)
        astContext.pushStatement(this)
        try {
            MutationQueryAnalyzer.apply(builder, analysisAst, sourceAst)
        } finally {
            astContext.popStatement()
        }
        freeze(astContext)
        return builder
    }

    abstract fun validateSemantics()

    abstract fun isUpsert(): Boolean

    abstract fun isConflictIgnored(): Boolean

    abstract fun conflictTargets(): List<Target>

    private fun validateCommand(returningSelections: List<Selection<*>>?) {
        addImplicitAssignments()
        if (assignments.isEmpty()) {
            throw IllegalStateException("At least one insert assignment is required")
        }
        validateSemantics()
        if (returningSelections != null) {
            if (returningSelections.isEmpty()) {
                throw IllegalArgumentException("The returning selection list cannot be empty")
            }
            for (selection in returningSelections) {
                validateReturningSelection(selection)
            }
        }
    }

    private fun addImplicitAssignments() {
        if (implicitAssignmentsAdded) {
            return
        }
        implicitAssignmentsAdded = true
        val type = this.type
        val inheritanceInfo = type.inheritanceInfo
        if (inheritanceInfo != null && type.discriminatorValue != null) {
            val prop = inheritanceInfo.getDiscriminatorProp(type)
            val value = inheritanceInfo.getDiscriminatorValue(type)
            addImplicit(prop, value)
            if (isUpsert()) {
                val expression = getTable<Table<*>>().get<Any?>(prop)
                discriminatorUpdatePredicate = expression.eq(value)
            }
        }
        val logicalDeletedInfo = type.logicalDeletedInfo
        if (logicalDeletedInfo != null) {
            addImplicit(logicalDeletedInfo.prop, logicalDeletedInfo.allocateInitializedValue())
        }
        val versionProp = type.versionProp
        if (versionProp != null) {
            addImplicit(versionProp, 0)
        }
        val idProp = if (type is AssociationType) null else type.idProp
        if (idProp != null && assignmentByProp(idProp) == null) {
            val generator = sqlClient.generatorContext.getIdGenerator(type)
            if (generator is SequenceIdGenerator) {
                var sql = sqlClient.dialect.getSelectIdFromSequenceSql(generator.sequenceName)
                if (sql.regionMatches(0, "select ", 0, 7, true)) {
                    sql = sql.substring(7)
                }
                val fromIndex = sql.lowercase(Locale.ROOT).lastIndexOf(" from ")
                if (fromIndex != -1) {
                    sql = sql.substring(0, fromIndex)
                }
                addImplicit(idProp, NativeSqlExpression<Any?>(idProp.elementClass, sql))
                val assignment = assignmentByProp(idProp)
                if (assignment != null) {
                    implicitSequenceIdTarget = assignment.target
                }
            } else if (generator != null && generator !is IdentityIdGenerator) {
                materializedIdRequired = true
            }
        }
    }

    private fun isMaterializedExecutionRequired(returningSelections: List<Selection<*>>?): Boolean {
        val dialect = sqlClient.dialect
        if (materializedIdRequired) {
            return true
        }
        if (type is AssociationType) {
            val associationType = type as AssociationType
            if (associationType.joinTableDeletedInfo != null ||
                associationType.joinTableFilterInfo != null) {
                return true
            }
        }
        val ctx = NativeInsertFromSelectContext(null, returningSelections)
        val renderer = dialect.getInsertFromSelectRenderer()
        if (sqlClient.triggerType != TriggerType.BINLOG_ONLY &&
            !renderer.isTransactionTriggerSupported(ctx)) {
            return true
        }
        return !renderer.isSupported(ctx)
    }

    private fun isUpdateExpressionAliasingSupported(): Boolean {
        val availableSources: MutableSet<Any?> = Collections.newSetFromMap(IdentityHashMap<Any?, Boolean>())
        for (assignment in assignments.values) {
            val source = assignment.insertSource
            if (source != null && assignment.target.definition!!.size() == 1) {
                availableSources.add(source)
            }
        }
        for (expression in collectMaterializedSourceExpressions()) {
            if (!availableSources.contains(expression)) {
                return false
            }
        }
        for (assignment in assignments.values) {
            if (assignment.updateExpression != null && assignment.target.definition!!.size() != 1) {
                return false
            }
        }
        return true
    }

    private fun isSimpleInsertedValueUpdate(): Boolean {
        if (hasNativeUpdatePredicates()) {
            return false
        }
        for (assignment in assignments.values) {
            if (assignment.updateExpression != null &&
                (assignment.target.definition!!.size() != 1 ||
                    assignment.updateExpression !== assignment.insertSource)) {
                return false
            }
        }
        return true
    }

    private fun hasNativeUpdatePredicates(): Boolean =
        discriminatorUpdatePredicate != null || updatePredicates.isNotEmpty()

    private fun nativeConflictTargets(): List<Target> {
        val targets = conflictTargets()
        if (targets.isEmpty() || isIdConflict(targets)) {
            return targets
        }
        val keyProps = ArrayList<ImmutableProp>(targets.size)
        for (target in targets) {
            keyProps.add(target.prop)
        }
        val conflictProps = MutationKeys.keyAndLogicalDeletedProps(type, keyProps)
        if (conflictProps.size == keyProps.size || nativeConflictPredicate() != null) {
            return targets
        }
        val nativeTargets = ArrayList(targets)
        for (conflictProp in conflictProps) {
            val assignment = assignmentByProp(conflictProp)
            if (assignment != null && !nativeTargets.contains(assignment.target)) {
                nativeTargets.add(assignment.target)
            }
        }
        return nativeTargets
    }

    private fun nativeConflictPredicate(): LogicalDeletedInfo? {
        val targets = conflictTargets()
        if (targets.isEmpty() || isIdConflict(targets)) {
            return null
        }
        return MutationKeys.logicalDeletedConflictPredicate(type)
    }

    private fun isIdConflict(targets: Collection<Target>): Boolean {
        val idProp = if (type is AssociationType) null else type.idProp
        if (idProp == null) {
            return false
        }
        val columns = LinkedHashSet<String>()
        for (target in targets) {
            columns.addAll(target.columnNames(sqlClient.metadataStrategy))
        }
        return columns == columnNames(Collections.singleton(idProp))
    }

    private fun isConflictTargetUnambiguous(): Boolean {
        val selectedColumns = LinkedHashSet<String>()
        for (target in conflictTargets()) {
            selectedColumns.addAll(target.columnNames(sqlClient.metadataStrategy))
        }
        val idProp = if (type is AssociationType) null else type.idProp
        if (idProp != null && selectedColumns == columnNames(Collections.singleton(idProp))) {
            return type.keyMatcher.toMap().isEmpty()
        }
        if (idProp != null && assignmentByProp(idProp) != null) {
            return false
        }
        val keyConstraintType = keyConstraintType()
        val constraint = keyUniqueConstraint(keyConstraintType)
        if (constraint == null || !constraint.noMoreUniqueConstraints) {
            return false
        }
        val keyGroups = keyConstraintType.keyMatcher.toMap()
        return keyGroups.size == 1 &&
            selectedColumns == columnNames(keyGroups.values.iterator().next())
    }

    private fun isNullableConflictTargetSupported(): Boolean {
        var nullable = false
        for (target in nativeConflictTargets()) {
            if (target.prop.isNullable) {
                nullable = true
                break
            }
        }
        if (!nullable) {
            return true
        }
        val constraint = keyUniqueConstraint(keyConstraintType())
        return constraint != null &&
            constraint.isNullNotDistinct &&
            sqlClient.dialect.isUpsertWithNullableKeySupported()
    }

    private fun keyConstraintType(): ImmutableType {
        val type = this.type
        val inheritanceInfo = type.inheritanceInfo
        return inheritanceInfo?.rootType ?: type
    }

    private fun keyUniqueConstraint(keyConstraintType: ImmutableType): KeyUniqueConstraint? {
        var constraint = type.javaClass.getAnnotation(KeyUniqueConstraint::class.java)
        if (constraint == null && keyConstraintType !== type) {
            constraint = keyConstraintType.javaClass.getAnnotation(KeyUniqueConstraint::class.java)
        }
        return constraint
    }

    private fun collectMaterializedSourceExpressions(): List<Expression<*>> {
        val ctx = AstContext(sqlClient)
        val expressions = ArrayList<Expression<*>>()
        val visited: MutableSet<Expression<*>> = Collections.newSetFromMap(IdentityHashMap<Expression<*>, Boolean>())
        val loadedSources = HashSet<Expression<*>>()
        for (assignment in assignments.values) {
            val source = assignment.insertSource
            if (source != null) {
                loadedSources.add(source)
            }
        }
        val visitor = object : AstVisitor(ctx) {
            override fun visitBaseTableExpression(
                baseTableOwner: BaseTableOwner,
                expression: Expression<*>
            ) {
                if (baseTableOwner.baseTable === sourceSymbol &&
                    !loadedSources.contains(expression) &&
                    visited.add(expression)) {
                    expressions.add(expression)
                }
            }
        }
        ctx.pushStatement(this)
        ctx.pushStatement(sourceQuery)
        try {
            for (assignment in assignments.values) {
                if (assignment.updateExpression != null &&
                    assignment.updateExpression !== assignment.insertSource) {
                    (assignment.updateExpression as Ast).accept(visitor)
                }
            }
            for (predicate in updatePredicates) {
                (predicate as Ast).accept(visitor)
            }
        } finally {
            ctx.popStatement()
            ctx.popStatement()
        }
        return expressions
    }

    private fun mutationMode(): InsertFromSelectMode =
        when {
            isUpsert() -> InsertFromSelectMode.UPSERT
            isConflictIgnored() -> InsertFromSelectMode.INSERT_IF_ABSENT
            else -> InsertFromSelectMode.INSERT
        }

    @Suppress("UNCHECKED_CAST")
    private fun <R> executeMaterialized(
        con: Connection,
        builder: SqlBuilder,
        returningSelections: List<Selection<*>>?,
        tupleCreator: TupleCreator<R>?
    ): MaterializedResult<R> {
        val sourceSelections = ArrayList<Selection<*>>(assignments.size)
        for (assignment in assignments.values) {
            val source = assignment.insertSource
            if (source != null) {
                sourceSelections.add(source)
            }
        }
        for (expression in materializedSourceExpressions) {
            sourceSelections.add(expression)
        }
        renderSourceSelect(builder, sourceSelections)
        val sql = builder.build()
        val sourceRows: List<Array<Any?>> = Selectors.select(
            sqlClient,
            con,
            sql._1,
            sql._2,
            sql._3,
            sourceSelections,
            object : TupleCreator<Array<Any?>> {
                override fun createTuple(args: Array<Any?>): Array<Any?> = args
            },
            ExecutionPurpose.command(QueryReason.NONE)
        )
        if (isUpsert()) {
            validateDistinctMaterializedKeys(sourceRows)
        }
        if (type is AssociationType) {
            return executeMaterializedAssociation(
                con,
                sourceRows,
                returningSelections,
                tupleCreator
            )
        }
        var affectedRowCount = 0
        val acceptedEntities: MutableList<Any>? =
            if (returningSelections != null) ArrayList() else null
        val returningFetcher: Fetcher<Any>? =
            if (returningSelections != null) materializedReturningFetcher(returningSelections) else null
        for (row in sourceRows) {
            val entity = createMaterializedEntity(row)
            var command: SimpleEntitySaveCommand<Any> = sqlClient
                .saveCommand(entity)
                .setMode(
                    when {
                        isUpsert() -> SaveMode.UPSERT
                        isConflictIgnored() -> SaveMode.INSERT_IF_ABSENT
                        else -> SaveMode.INSERT_ONLY
                    }
                )
                .setVersionMode(VersionMode.ASSIGNMENT)
            var implementor = command as SaveCommandImplementor
            if (isUpsert() || isConflictIgnored()) {
                implementor = implementor.setExactConflictTargetRequired(
                    !isIdConflict(conflictTargets())
                ) as SaveCommandImplementor
            }
            if (isUpsert()) {
                implementor = implementor.setForceMatchedUpdate() as SaveCommandImplementor
            }
            command = implementor as SimpleEntitySaveCommand<Any>
            if (isUpsert() || isConflictIgnored()) {
                val conflictTargets = conflictTargets()
                val idProp = type.idProp
                val conflictColumns = LinkedHashSet<String>()
                val keyPropSet = LinkedHashSet<ImmutableProp>()
                for (conflictTarget in conflictTargets) {
                    conflictColumns.addAll(
                        conflictTarget.columnNames(sqlClient.metadataStrategy)
                    )
                    keyPropSet.add(materializedProp(conflictTarget.prop))
                }
                if (idProp == null ||
                    conflictColumns != columnNames(Collections.singleton(idProp))) {
                    val keyProps = keyPropSet.toTypedArray()
                    if (keyProps.isEmpty()) {
                        throw AssertionError("Internal bug: No materialized conflict key property")
                    }
                    command = command.setKeyProps(*keyProps)
                }
            }
            if (isUpsert()) {
                var mask: UpsertMask<*> = UpsertMask
                    .of(type.javaClass)
                    .forbidInsert()
                    .forbidUpdate()
                for (assignment in assignments.values) {
                    val maskPath = materializedPath(assignment.target)
                    if (assignment.insertSource != null) {
                        mask = mask.addInsertablePath(*maskPath)
                    }
                    if (assignment.updateExpression != null) {
                        mask = mask.addUpdatablePath(*maskPath)
                    }
                }
                command = command.setUpsertMask(mask)
                command = configureMaterializedSaveCommand(command, row)
            }
            val result = if (returningFetcher != null) {
                command.execute(con, returningFetcher)
            } else {
                command.execute(con)
            }
            affectedRowCount += result.totalAffectedRowCount
            if (acceptedEntities != null && result.isAccepted) {
                acceptedEntities.add(result.modifiedEntity)
            }
        }
        val rows: List<R> = if (returningSelections != null) {
            mapEntityReturning(con, acceptedEntities!!, returningSelections, tupleCreator)
        } else {
            Collections.emptyList()
        }
        return MaterializedResult(affectedRowCount, rows)
    }

    @Suppress("UNCHECKED_CAST")
    private fun configureMaterializedSaveCommand(
        command: SimpleEntitySaveCommand<Any>,
        row: Array<Any?>
    ): SimpleEntitySaveCommand<Any> {
        var implementor = command as SaveCommandImplementor
        for (assignment in assignments.values) {
            if (assignment.updateExpression != null &&
                assignment.updateExpression !== assignment.insertSource) {
                val raw = assignment.updateExpression as ExpressionImplementor<*>
                implementor = implementor.setEntityAssignment(
                    materializedAssignmentGetter(assignment.target),
                    SaveAssignmentExpression<Any, Table<Any>, Any?> { target, values ->
                        MaterializedExpression(
                            raw as ExpressionImplementor<Any?>,
                            materializedSaveReplacements(row, target, values)
                        )
                    }
                ) as SaveCommandImplementor
            }
        }
        if (updatePredicates.isNotEmpty()) {
            val raw = Predicate.and(*updatePredicates.toTypedArray()) as PredicateImplementor
            implementor = implementor.setEntityUpdateWhere(
                type,
                UpdateCondition<Any, Table<Any>> { target, values ->
                    MaterializedPredicate(
                        raw,
                        materializedSaveReplacements(row, target, values)
                    )
                }
            ) as SaveCommandImplementor
        }
        return implementor as SimpleEntitySaveCommand<Any>
    }

    private fun materializedSaveReplacements(
        row: Array<Any?>,
        target: Table<*>,
        values: ValueExpressionFactory<*>
    ): MutableMap<Any?, Any?> {
        val replacements = materializedSourceReplacements(
            row,
            materializedSourceExpressions
        )
        replacements[getTable<TableLike<*>>()] = target
        for (assignment in assignments.values) {
            val insertSource = assignment.insertSource ?: continue
            val prop = materializedProp(assignment.target.prop)
            val replacement: Expression<*> =
                if (assignment.target.expr.path == null &&
                    !prop.isAssociation(TargetLevel.PERSISTENT) &&
                    !prop.isEmbedded(EmbeddedLevel.SCALAR)) {
                    values.newValue<Any?>(prop)
                } else {
                    materializedLiteral(
                        insertSource,
                        row[assignmentIndex(assignment)]
                    )
                }
            replacements[insertSource] = replacement
        }
        return replacements
    }

    private fun createMaterializedEntity(row: Array<Any?>): Any =
        Internal.produce(type, null) { draft ->
            val spi = draft as DraftSpi
            var index = 0
            val embeddedValues = LinkedHashMap<ImmutableProp, MutableMap<String, Any?>>()
            for (assignment in assignments.values) {
                if (assignment.insertSource == null) {
                    continue
                }
                val value = row[index++]
                val prop = materializedProp(assignment.target.prop)
                val path = assignment.target.expr.path
                if (path != null) {
                    embeddedValues.getOrPut(prop) { LinkedHashMap() }[path] = value
                    continue
                }
                var actualValue = value
                if (prop.isAssociation(TargetLevel.ENTITY) && actualValue != null) {
                    actualValue = ImmutableObjects.makeIdOnly(prop.targetType!!, actualValue)
                }
                spi.__set(prop.id, actualValue)
            }
            for ((prop, pathValues) in embeddedValues) {
                spi.__set(
                    prop.id,
                    createMaterializedEmbedded(prop.targetType!!, pathValues)
                )
            }
        } as Any

    private fun materializedProp(prop: ImmutableProp): ImmutableProp =
        type.props[prop.name] ?: prop

    private fun materializedAssignmentGetter(target: Target): PropertyGetter {
        val definition = target.definition!!
        if (definition.size() == 1) {
            for (getter in PropertyGetter.propertyGetters(sqlClient, materializedProp(target.prop))) {
                if (definition.name(0) == getter.metadata().columnName) {
                    return getter
                }
            }
        }
        throw IllegalArgumentException("A custom update expression must assign a single physical column: " + target.expr)
    }

    private fun materializedPath(target: Target): Array<ImmutableProp> {
        val props = ArrayList<ImmutableProp>()
        var prop = materializedProp(target.prop)
        props.add(prop)
        val path = target.expr.path
        if (path != null) {
            var currentType: ImmutableType? = prop.targetType
            val rootType = currentType!!
            if (rootType.isEntity) {
                currentType = rootType.idProp!!.targetType
            }
            for (part in path.split(".")) {
                prop = currentType!!.getProp(part)
                props.add(prop)
                currentType = prop.targetType
            }
        }
        return props.toTypedArray()
    }

    @Suppress("UNCHECKED_CAST")
    private fun materializedReturningFetcher(selections: List<Selection<*>>): Fetcher<Any> {
        var fetcher: org.babyfish.jimmer.sql.fetcher.impl.FetcherImplementor<Any> =
            FetcherImpl(type.javaClass as Class<Any>)
        for (selection in selections) {
            val target = Target.of(
                selection as PropExpression<*>,
                sqlClient.metadataStrategy
            )
            fetcher = fetcher.add(materializedProp(target.prop).name, IdOnlyFetchType.RAW)
        }
        return fetcher
    }

    private fun createMaterializedEmbedded(
        type: ImmutableType,
        pathValues: Map<String, Any?>
    ): Any =
        Internal.produce(type, null) { draft ->
            val spi = draft as DraftSpi
            val nestedValues = LinkedHashMap<String, MutableMap<String, Any?>>()
            for ((path, value) in pathValues) {
                val dotIndex = path.indexOf('.')
                if (dotIndex == -1) {
                    val prop = type.getProp(path)
                    spi.__set(prop.id, value)
                } else {
                    nestedValues
                        .getOrPut(path.substring(0, dotIndex)) { LinkedHashMap() }[path.substring(dotIndex + 1)] = value
                }
            }
            for ((propName, values) in nestedValues) {
                val prop = type.getProp(propName)
                spi.__set(
                    prop.id,
                    createMaterializedEmbedded(prop.targetType!!, values)
                )
            }
        } as Any

    private fun materializedSourceReplacements(
        row: Array<Any?>,
        sourceExpressions: List<Expression<*>>
    ): MutableMap<Any?, Any?> {
        val replacements = HashMap<Any?, Any?>()
        val offset = insertTargets().size
        for (i in sourceExpressions.indices) {
            val sourceExpression = sourceExpressions[i]
            val value = row[offset + i]
            val replacement = materializedLiteral(sourceExpression, value)
            replacements[sourceExpression] = replacement
        }
        return replacements
    }

    private fun materializedLiteral(expression: Expression<*>, value: Any?): Expression<*> =
        if (value != null) {
            Expression.value(value)
        } else {
            Expression.nullValue((expression as ExpressionImplementor<*>).type)
        }

    private fun findMaterializedEntityById(con: Connection, id: Any?): Any {
        val query = MutableRootQueryImpl<Table<Any>>(
            sqlClient,
            getTable<TableLike<*>>() as TableProxy<*>,
            ExecutionPurpose.MUTATE,
            FilterLevel.IGNORE_ALL
        )
        val table = query.getTable<Table<Any>>()
        query.where(table.get<Any?>(type.idProp!!).eq(id))
        val entities: List<Any> = query.select(table).execute(con)
        if (entities.isEmpty()) {
            throw ExecutionException(
                "Cannot reload the row mutated by insert/upsert-from-select, id: " + id
            )
        }
        return entities[0]
    }

    private fun validateDistinctMaterializedKeys(rows: List<Array<Any?>>) {
        val keyIndexes = ArrayList<Int>()
        var index = 0
        for (assignment in assignments.values) {
            if (assignment.insertSource == null) {
                continue
            }
            if (assignment.role == Role.KEY) {
                keyIndexes.add(index)
            }
            index++
        }
        val keys = HashSet<List<Any?>>()
        for (row in rows) {
            val key = ArrayList<Any?>(keyIndexes.size)
            for (keyIndex in keyIndexes) {
                key.add(row[keyIndex])
            }
            if (!keys.add(key)) {
                throw IllegalArgumentException(
                    "The materialized upsert source contains duplicate key " + key
                )
            }
        }
    }

    private fun <R> executeMaterializedAssociation(
        con: Connection,
        sourceRows: List<Array<Any?>>,
        returningSelections: List<Selection<*>>?,
        tupleCreator: TupleCreator<R>?
    ): MaterializedResult<R> {
        val associationType = type as AssociationType
        val sourceAssignment = assignmentByProp(associationType.sourceProp)
        val targetAssignment = assignmentByProp(associationType.targetProp)
        val sourceIndex = assignmentIndex(sourceAssignment)
        val targetIndex = assignmentIndex(targetAssignment)
        val associations = sqlClient
            .getAssociations(associationType)
            .forConnection(con)
        var affectedRowCount = 0
        val acceptedRows: MutableList<Array<Any?>>? =
            if (returningSelections != null) ArrayList() else null
        for (row in sourceRows) {
            val command = associations
                .saveCommand(row[sourceIndex], row[targetIndex])
                .ignoreConflict(isConflictIgnored())
                .deleteUnnecessary(false) as AssociationSaveCommandImpl
            val count = if (isConflictIgnored()) {
                command.executeWithCheckingExistence(con)
            } else {
                command.execute(con)
            }
            affectedRowCount += count
            if (acceptedRows != null && (!isConflictIgnored() || count != 0)) {
                acceptedRows.add(row)
            }
        }
        if (returningSelections == null) {
            return MaterializedResult(affectedRowCount, Collections.emptyList())
        }
        val accepted = acceptedRows!!
        val rows = ArrayList<R>(accepted.size)
        for (acceptedRow in accepted) {
            val values = arrayOfNulls<Any?>(returningSelections.size)
            for (i in values.indices) {
                val target = Target.of(
                    returningSelections[i] as PropExpression<*>,
                    sqlClient.metadataStrategy
                )
                values[i] = if (target.prop.toOriginal() === associationType.sourceProp.toOriginal()) {
                    acceptedRow[sourceIndex]
                } else {
                    acceptedRow[targetIndex]
                }
            }
            rows.add(toReturningRow(values, tupleCreator))
        }
        return MaterializedResult(affectedRowCount, rows)
    }

    private fun assignmentIndex(expected: Assignment?): Int {
        var index = 0
        for (assignment in assignments.values) {
            if (assignment.insertSource == null) {
                continue
            }
            if (assignment === expected) {
                return index
            }
            index++
        }
        throw AssertionError("Internal bug: assignment is not part of the command")
    }

    private fun <R> mapEntityReturning(
        con: Connection,
        entities: List<Any>,
        returningSelections: List<Selection<*>>,
        tupleCreator: TupleCreator<R>?
    ): List<R> {
        val rows = ArrayList<R>(entities.size)
        for (entity in entities) {
            var spi = entity as ImmutableSpi
            for (selection in returningSelections) {
                val target = Target.of(
                    selection as PropExpression<*>,
                    sqlClient.metadataStrategy
                )
                if (!isMaterializedTargetLoaded(spi, target)) {
                    val id = spi.__get(type.idProp!!.id)
                    spi = findMaterializedEntityById(con, id) as ImmutableSpi
                    break
                }
            }
            val values = arrayOfNulls<Any?>(returningSelections.size)
            for (i in values.indices) {
                val target = Target.of(
                    returningSelections[i] as PropExpression<*>,
                    sqlClient.metadataStrategy
                )
                var value = materializedTargetValue(spi, target)
                if (target.prop.isAssociation(TargetLevel.ENTITY) && value != null) {
                    val targetSpi = value as ImmutableSpi
                    value = targetSpi.__get(target.prop.targetType!!.idProp!!.id)
                }
                values[i] = value
            }
            rows.add(toReturningRow(values, tupleCreator))
        }
        return rows
    }

    private fun isMaterializedTargetLoaded(spi: ImmutableSpi, target: Target): Boolean {
        val propId = target.prop.id
        if (!spi.__isLoaded(propId)) {
            return false
        }
        var value = spi.__get(propId)
        val path = target.expr.path
        if (path == null || value == null) {
            return true
        }
        var type: ImmutableType? = target.prop.targetType!!
        var nested = value as ImmutableSpi
        for (part in path.split(".")) {
            val prop = type!!.getProp(part)
            if (!nested.__isLoaded(prop.id)) {
                return false
            }
            value = nested.__get(prop.id)
            if (value == null) {
                return true
            }
            type = prop.targetType
            if (type != null) {
                nested = value as ImmutableSpi
            }
        }
        return true
    }

    private fun materializedTargetValue(spi: ImmutableSpi, target: Target): Any? {
        var value = spi.__get(target.prop.id)
        val path = target.expr.path
        if (path == null || value == null) {
            return value
        }
        var type: ImmutableType? = target.prop.targetType
        var nested = value as ImmutableSpi
        for (part in path.split(".")) {
            val prop = type!!.getProp(part)
            value = nested.__get(prop.id)
            if (value == null) {
                return null
            }
            type = prop.targetType
            if (type != null) {
                nested = value as ImmutableSpi
            }
        }
        return value
    }

    @Suppress("UNCHECKED_CAST")
    private fun <R> toReturningRow(values: Array<Any?>, tupleCreator: TupleCreator<R>?): R {
        if (tupleCreator != null) {
            return tupleCreator.createTuple(values)
        }
        return when (values.size) {
            1 -> values[0] as R
            2 -> Tuple2(values[0], values[1]) as R
            3 -> Tuple3(values[0], values[1], values[2]) as R
            4 -> Tuple4(values[0], values[1], values[2], values[3]) as R
            5 -> Tuple5(values[0], values[1], values[2], values[3], values[4]) as R
            6 -> Tuple6(values[0], values[1], values[2], values[3], values[4], values[5]) as R
            7 -> Tuple7(values[0], values[1], values[2], values[3], values[4], values[5], values[6]) as R
            8 -> Tuple8(values[0], values[1], values[2], values[3], values[4], values[5], values[6], values[7]) as R
            9 -> Tuple9(values[0], values[1], values[2], values[3], values[4], values[5], values[6], values[7], values[8]) as R
            else -> throw AssertionError("Internal bug: Illegal returning value count " + values.size)
        }
    }

    private fun addImplicit(prop: ImmutableProp, value: Any?) {
        val existing = assignmentByProp(prop)
        if (existing != null && existing.insertSource != null) {
            return
        }
        val expression = getTable<Table<*>>().get<Any?>(prop)
        val sourceExpression: Expression<*> = if (value is Expression<*>) {
            value
        } else {
            Expression.any().value(value)
        }
        if (existing != null) {
            assignments[existing.target] = Assignment(
                existing.target,
                sourceExpression,
                existing.updateExpression,
                Role.MERGE
            )
        } else {
            @Suppress("UNCHECKED_CAST")
            addAssignment(
                expression as PropExpression<Any?>,
                sourceExpression as Expression<Any?>,
                null,
                Role.INSERT
            )
        }
    }

    fun assignmentByProp(prop: ImmutableProp): Assignment? {
        val original = prop.toOriginal()
        for (assignment in assignments.values) {
            if (assignment.target.prop.toOriginal() === original) {
                return assignment
            }
        }
        return null
    }

    fun validateUniqueTargets(targets: Collection<Target>, label: String): List<Target> {
        if (targets.isEmpty()) {
            throw IllegalArgumentException("$label cannot be empty")
        }
        val distinctTargets = LinkedHashSet<Target>()
        for (target in targets) {
            if (!distinctTargets.add(target)) {
                throw IllegalArgumentException(
                    "Duplicate $label property \"" + target.expr + "\""
                )
            }
            if (!assignments.containsKey(target)) {
                throw IllegalArgumentException(
                    "The $label property \"" + target.expr + "\" has no insert assignment"
                )
            }
        }
        if (!isUnique(targets)) {
            throw IllegalArgumentException(
                "The $label properties $targets do not uniquely identify a target row"
            )
        }
        return ArrayList(targets)
    }

    private fun isUnique(targets: Collection<Target>): Boolean {
        val type = this.type
        val columns = LinkedHashSet<String>()
        for (target in targets) {
            columns.addAll(target.columnNames(sqlClient.metadataStrategy))
        }
        val idProp = if (type is AssociationType) null else type.idProp
        if (idProp != null && columns == columnNames(Collections.singleton(idProp))) {
            return true
        }
        if (type is AssociationType) {
            return columns == columnNames(
                listOf(
                    type.getProp("source"),
                    type.getProp("target")
                )
            )
        }
        for (group in type.keyMatcher.toMap().values) {
            if (columns == columnNames(group)) {
                return true
            }
        }
        return false
    }

    private fun columnNames(props: Collection<ImmutableProp>): Set<String> {
        val names = LinkedHashSet<String>()
        val strategy = sqlClient.metadataStrategy
        for (prop in props) {
            val storage = prop.getStorage<Storage>(strategy)
            if (storage is ColumnDefinition) {
                for (name in storage) {
                    names.add(name)
                }
            }
        }
        return names
    }

    fun inferConflictTargets(): List<Target> {
        val type = this.type
        val idProp = if (type is AssociationType) null else type.idProp
        if (idProp != null) {
            val idTargets = targetsForUniqueProps(Collections.singleton(idProp))
            if (idTargets.isNotEmpty()) {
                return idTargets
            }
        }
        if (type is AssociationType) {
            val associationTargets = targetsForUniqueProps(
                listOf(
                    type.getProp("source"),
                    type.getProp("target")
                )
            )
            if (associationTargets.isNotEmpty()) {
                return associationTargets
            }
        }
        for (group in type.keyMatcher.toMap().values) {
            val targets = targetsForUniqueProps(group)
            if (targets.isNotEmpty()) {
                return targets
            }
        }
        throw IllegalStateException(
            "Cannot infer an eligible conflict key for target type \"" + type + "\""
        )
    }

    private fun targetsForUniqueProps(props: Collection<ImmutableProp>): List<Target> {
        val originals = LinkedHashSet<ImmutableProp>()
        for (prop in props) {
            originals.add(prop.toOriginal())
        }
        val targets = ArrayList<Target>()
        val assignedColumns = LinkedHashSet<String>()
        for (assignment in assignments.values) {
            if (assignment.insertSource != null &&
                originals.contains(assignment.target.prop.toOriginal())) {
                targets.add(assignment.target)
                assignedColumns.addAll(
                    assignment.target.columnNames(sqlClient.metadataStrategy)
                )
            }
        }
        return if (assignedColumns == columnNames(props)) targets else Collections.emptyList()
    }

    private fun validateReturningSelection(selection: Selection<*>) {
        if (selection !is PropExpression<*>) {
            throw IllegalArgumentException(
                "Insert/upsert returning supports only physical target properties"
            )
        }
        val target = Target.of(
            selection as PropExpression<*>,
            sqlClient.metadataStrategy
        )
        validateTarget(target)
    }

    private fun renderMutation(builder: SqlBuilder, returningSelections: List<Selection<*>>?) {
        val dialect = sqlClient.dialect
        val ctx = NativeInsertFromSelectContext(builder, returningSelections)
        val renderer = dialect.getInsertFromSelectRenderer()
        if (!renderer.isSupported(ctx)) {
            throw unsupported("native " + mutationMode().name.lowercase(Locale.ROOT))
        }
        renderer.render(ctx)
    }

    private fun renderSourceSelect(builder: SqlBuilder) {
        val selections = ArrayList<Selection<*>>(assignments.size)
        for (assignment in assignments.values) {
            val source = assignment.insertSource
            if (source != null) {
                selections.add(source)
            }
        }
        renderSourceSelect(builder, selections)
    }

    private fun renderSourceSelect(builder: SqlBuilder, selections: List<Selection<*>>) {
        val astContext = builder.astContext
        astContext.pushStatement(this)
        astContext.pushStatement(sourceQuery)
        try {
            builder.enter(AbstractSqlBuilder.ScopeType.SELECT)
            for (selection in selections) {
                builder.separator()
                renderExpression(builder, selection as Expression<*>, true)
            }
            builder.leave()
            builder.from()
            sourceTable.realTable(builder.queryRenderContext!!).renderTo(builder, false)
        } finally {
            astContext.popStatement()
            astContext.popStatement()
        }
    }

    private fun insertTargets(): List<Target> {
        val targets = ArrayList<Target>(assignments.size)
        for (assignment in assignments.values) {
            if (assignment.insertSource != null) {
                targets.add(assignment.target)
            }
        }
        return targets
    }

    private fun updateAssignments(): List<Assignment> {
        val list = ArrayList<Assignment>()
        for (assignment in assignments.values) {
            if (assignment.updateExpression != null) {
                list.add(assignment)
            }
        }
        return list
    }

    private fun fakeUpdateTarget(): Target {
        var prop = (type as ImmutableTypeImplementor).fakeUpdateProp
        if (prop == null) {
            prop = type.idProp
        }
        if (prop == null) {
            throw unsupported("fake update column selection")
        }
        return Target.of(
            getTable<Table<*>>().get<Any?>(prop),
            sqlClient.metadataStrategy
        )
    }

    private fun renderTargets(builder: SqlBuilder, targets: Collection<Target>, prefix: String?) {
        for (target in targets) {
            builder.separator()
            renderTarget(builder, target, prefix)
        }
    }

    private fun renderTarget(builder: SqlBuilder, target: Target, prefix: String?) {
        builder.definition(prefix, target.definition!!)
    }

    private fun renderExpression(builder: SqlBuilder, expression: Expression<*>, ignoreBrackets: Boolean) {
        if (expression is PropExpressionImplementor<*>) {
            expression.renderTo(builder, ignoreBrackets)
        } else {
            (expression as Ast).renderTo(builder)
        }
    }

    private fun renderReturningSelections(builder: SqlBuilder, selections: List<Selection<*>>) {
        builder.enter(AbstractSqlBuilder.ScopeType.COMMA)
        for (selection in selections) {
            val target = Target.of(
                selection as PropExpression<*>,
                sqlClient.metadataStrategy
            )
            builder.separator()
            renderTarget(builder, target, null)
        }
        builder.leave()
    }

    private fun targetAlias(builder: SqlBuilder): String =
        builder.alias(tableLikeImplementor!!.realTable(builder.queryRenderContext!!))

    private inner class NativeInsertFromSelectContext(
        private val sqlBuilder: SqlBuilder?,
        private val returningSelections: List<Selection<*>>?
    ) : InsertFromSelectContext {

        private var sourceTableReplacements: Map<Any?, String> = Collections.emptyMap<Any?, String>()

        override fun getMode(): InsertFromSelectMode = mutationMode()

        override fun hasReturning(): Boolean = returningSelections != null

        override fun hasUpdateAssignments(): Boolean = updateAssignments().isNotEmpty()

        override fun hasUpdatePredicates(): Boolean = hasNativeUpdatePredicates()

        override fun hasConflictPredicate(): Boolean = nativeConflictPredicate() != null

        override fun isUpdateExpressionAliasingSupported(): Boolean =
            this@AbstractInsertFromSelectImpl.isUpdateExpressionAliasingSupported()

        override fun isSimpleInsertedValueUpdate(): Boolean =
            this@AbstractInsertFromSelectImpl.isSimpleInsertedValueUpdate()

        override fun isConflictTargetUnambiguous(): Boolean =
            this@AbstractInsertFromSelectImpl.isConflictTargetUnambiguous()

        override fun isNullableConflictTargetSupported(): Boolean =
            this@AbstractInsertFromSelectImpl.isNullableConflictTargetSupported()

        override fun sql(sql: String): InsertFromSelectContext {
            builder().sql(sql)
            return this
        }

        override fun enter(type: AbstractSqlBuilder.ScopeType): InsertFromSelectContext {
            builder().enter(type)
            return this
        }

        override fun separator(): InsertFromSelectContext {
            builder().separator()
            return this
        }

        override fun leave(): InsertFromSelectContext {
            builder().leave()
            return this
        }

        override fun appendTableName(): InsertFromSelectContext {
            builder().sql(this@AbstractInsertFromSelectImpl.type.getTableName(sqlClient.metadataStrategy))
            return this
        }

        override fun appendTargetAlias(): InsertFromSelectContext {
            val builder = builder()
            builder.sql(targetAlias(builder))
            return this
        }

        override fun appendInsertColumns(): InsertFromSelectContext {
            renderTargets(builder(), insertTargets(), null)
            return this
        }

        override fun appendConflictColumns(): InsertFromSelectContext {
            renderTargets(builder(), nativeConflictTargets(), null)
            return this
        }

        override fun appendConflictPredicate(withTargetAlias: Boolean): InsertFromSelectContext {
            val logicalDeletedInfo = nativeConflictPredicate()
                ?: throw IllegalStateException("No conflict predicate is available")
            val builder = builder()
            builder.logicalDeleteConflictPredicate(
                logicalDeletedInfo,
                if (withTargetAlias) targetAlias(builder) else null
            )
            return this
        }

        override fun appendSourceSelect(): InsertFromSelectContext {
            renderSourceSelect(builder())
            return this
        }

        override fun appendSourceTable(): InsertFromSelectContext {
            val builder = builder()
            withSourceScope {
                if (!hasSourceTableJoins(builder.astContext)) {
                    sourceTable.realTable(builder.queryRenderContext!!).renderTo(builder, false)
                    return@withSourceScope
                }
                // MERGE requires one source relation whose columns are visible to
                // ON, UPDATE and INSERT, including values from joins added outside the base query.
                val expressions = LinkedHashSet<Expression<*>>()
                acceptForAnalysis(object : AstVisitor(builder.astContext) {
                    override fun visitPropExpression(table: RealTable, expression: PropExpressionImplementor<*>) {
                        val owner = table.baseTableOwner
                        if (owner != null && owner.baseTable === sourceSymbol) {
                            expressions.add(expression)
                        }
                    }

                    override fun visitBaseTableExpression(owner: BaseTableOwner, expression: Expression<*>) {
                        if (owner.baseTable === sourceSymbol) {
                            expressions.add(expression)
                        }
                    }
                })
                builder.enter(AbstractSqlBuilder.ScopeType.SUB_QUERY)
                renderSourceSelect(builder, ArrayList(expressions))
                val sourceAlias = builder.alias(sourceTable.realTable(builder.queryRenderContext!!))
                builder.leave().sql(" ").sql(sourceAlias).enter(AbstractSqlBuilder.ScopeType.TUPLE)
                val replacements = HashMap<Any?, String>()
                var index = 0
                for (expression in expressions) {
                    val size = ValueGetter.valueGetters(
                        sqlClient,
                        expression as Expression<Any?>,
                        null
                    ).size
                    val columns = StringJoiner(
                        ", ",
                        if (size > 1) "(" else "",
                        if (size > 1) ")" else ""
                    )
                    for (i in 0 until size) {
                        val column = "c" + ++index
                        builder.separator().sql(column)
                        columns.add(sourceAlias + '.' + column)
                    }
                    replacements[expression] = columns.toString()
                }
                builder.leave()
                sourceTableReplacements = replacements
            }
            return this
        }

        private fun hasSourceTableJoins(ctx: AstContext): Boolean {
            for (selection in (sourceTable as BaseTableImplementor).selections) {
                if (selection is Table<*>) {
                    val table = TableProxies.resolve(selection as Table<*>, ctx)
                    for (child in table.realTable(ctx)) {
                        if (ctx.getTableUsedState(child) != TableUsedState.NONE) {
                            return true
                        }
                    }
                }
            }
            return false
        }

        override fun appendConflictCondition(): InsertFromSelectContext {
            val builder = builder()
            withSourceScope {
                val alias = targetAlias(builder)
                for (conflictTarget in nativeConflictTargets()) {
                    val assignment = assignments[conflictTarget]!!
                    builder.separator()
                    renderTarget(builder, conflictTarget, alias)
                    builder.sql(" = ")
                    renderExpression(builder, assignment.insertSource!!, false)
                }
            }
            return this
        }

        override fun appendInsertValues(): InsertFromSelectContext {
            val builder = builder()
            withSourceScope {
                for (assignment in assignments.values) {
                    val insertSource = assignment.insertSource ?: continue
                    builder.separator()
                    val replacement = sourceTableReplacements[insertSource]
                    if (replacement != null && replacement.startsWith("(")) {
                        builder.sql(replacement.substring(1, replacement.length - 1))
                    } else {
                        renderExpression(builder, insertSource, true)
                    }
                }
            }
            return this
        }

        override fun appendUpdateAssignments(
            targetAlias: Boolean,
            insertedValuePrefix: String?,
            insertedValueSuffix: String?
        ): InsertFromSelectContext {
            val builder = builder()
            withSourceScope(insertedValueReplacements(insertedValuePrefix, insertedValueSuffix)) {
                val targetPrefix = if (targetAlias) this@AbstractInsertFromSelectImpl.targetAlias(builder) else null
                for (assignment in updateAssignments()) {
                    builder.separator()
                    renderTarget(builder, assignment.target, targetPrefix)
                    builder.sql(" = ")
                    if (insertedValuePrefix != null && assignment.updateExpression === assignment.insertSource) {
                        builder.sql(insertedValuePrefix)
                        renderTarget(builder, assignment.target, null)
                        if (insertedValueSuffix != null) {
                            builder.sql(insertedValueSuffix)
                        }
                    } else {
                        renderExpression(builder, assignment.updateExpression!!, false)
                    }
                }
            }
            return this
        }

        override fun appendFakeUpdateAssignment(
            leftTargetAlias: Boolean,
            rightTargetAlias: Boolean
        ): InsertFromSelectContext {
            val builder = builder()
            val fake = fakeUpdateTarget()
            renderTarget(builder, fake, if (leftTargetAlias) targetAlias(builder) else null)
            builder.sql(" = ")
            renderTarget(builder, fake, if (rightTargetAlias) targetAlias(builder) else null)
            return this
        }

        override fun appendUpdatePredicates(
            insertedValuePrefix: String?,
            insertedValueSuffix: String?
        ): InsertFromSelectContext {
            val builder = builder()
            withSourceScope(insertedValueReplacements(insertedValuePrefix, insertedValueSuffix)) {
                val discriminator = discriminatorUpdatePredicate
                if (discriminator != null) {
                    builder.separator()
                    (discriminator as Ast).renderTo(builder)
                }
                for (predicate in updatePredicates) {
                    builder.separator()
                    (predicate as Ast).renderTo(builder)
                }
            }
            return this
        }

        override fun appendReturning(): InsertFromSelectContext {
            val selections = returningSelections
                ?: throw IllegalStateException("No returning selections are available")
            renderReturningSelections(builder(), selections)
            return this
        }

        private fun builder(): SqlBuilder =
            sqlBuilder ?: throw IllegalStateException("The capability context cannot render SQL")

        private fun insertedValueReplacements(
            prefix: String?,
            suffix: String?
        ): Map<Any?, String> {
            if (prefix == null) {
                return Collections.emptyMap<Any?, String>()
            }
            val actualSuffix = suffix ?: ""
            val map = HashMap<Any?, String>()
            for (assignment in assignments.values) {
                val insertSource = assignment.insertSource ?: continue
                val definition = assignment.target.definition
                if (definition != null && definition.size() == 1) {
                    map[insertSource] = prefix + definition.name(0) + actualSuffix
                }
            }
            return map
        }

        private fun withSourceScope(block: () -> Unit) {
            withSourceScope(Collections.emptyMap<Any?, String>(), block)
        }

        private fun withSourceScope(replacements: Map<Any?, String>, block: () -> Unit) {
            val astContext = builder().astContext
            astContext.pushStatement(this@AbstractInsertFromSelectImpl)
            astContext.pushStatement(sourceQuery)
            val sourceReplacements = sourceTableReplacements
            if (sourceReplacements.isNotEmpty()) {
                astContext.pushMutationExpressionMap(sourceReplacements)
            }
            if (replacements.isNotEmpty()) {
                astContext.pushMutationExpressionMap(replacements)
            }
            try {
                block()
            } finally {
                if (replacements.isNotEmpty()) {
                    astContext.popMutationExpressionMap()
                }
                if (sourceReplacements.isNotEmpty()) {
                    astContext.popMutationExpressionMap()
                }
                astContext.popStatement()
                astContext.popStatement()
            }
        }
    }

    fun unsupported(capability: String): ExecutionException =
        ExecutionException(
            "Dialect \"" + sqlClient.dialect.javaClass.name +
                "\" cannot preserve " + (if (isUpsert()) "upsert" else "insert") +
                "-from-select semantics: unsupported " + capability
        )

    private fun acceptForAnalysis(visitor: AstVisitor) {
        val astContext = visitor.astContext
        astContext.pushStatement(this)
        astContext.pushStatement(sourceQuery)
        try {
            visitor.visitStatement(this)
            visitor.visitStatement(sourceQuery)
            for (assignment in assignments.values) {
                (assignment.target.expr as Ast).accept(visitor)
                if (assignment.insertSource != null) {
                    (assignment.insertSource as Ast).accept(visitor)
                }
                if (assignment.updateExpression != null) {
                    (assignment.updateExpression as Ast).accept(visitor)
                }
            }
            for (predicate in updatePredicates) {
                (predicate as Ast).accept(visitor)
            }
            if (discriminatorUpdatePredicate != null) {
                (discriminatorUpdatePredicate as Ast).accept(visitor)
            }
        } finally {
            astContext.popStatement()
            astContext.popStatement()
        }
    }

    override fun <R> returning(selection: Selection<R>): SelectionExecutable<R> =
        returning0<R>(listOf<Selection<*>>(selection), null)

    override fun <T1, T2> returning(
        selection1: Selection<T1>,
        selection2: Selection<T2>
    ): SelectionExecutable<Tuple2<T1, T2>> =
        returning0<Tuple2<T1, T2>>(listOf<Selection<*>>(selection1, selection2), null)

    override fun <T1, T2, T3> returning(
        selection1: Selection<T1>,
        selection2: Selection<T2>,
        selection3: Selection<T3>
    ): SelectionExecutable<Tuple3<T1, T2, T3>> =
        returning0<Tuple3<T1, T2, T3>>(listOf<Selection<*>>(selection1, selection2, selection3), null)

    override fun <T1, T2, T3, T4> returning(
        selection1: Selection<T1>,
        selection2: Selection<T2>,
        selection3: Selection<T3>,
        selection4: Selection<T4>
    ): SelectionExecutable<Tuple4<T1, T2, T3, T4>> =
        returning0<Tuple4<T1, T2, T3, T4>>(listOf<Selection<*>>(selection1, selection2, selection3, selection4), null)

    override fun <T1, T2, T3, T4, T5> returning(
        selection1: Selection<T1>,
        selection2: Selection<T2>,
        selection3: Selection<T3>,
        selection4: Selection<T4>,
        selection5: Selection<T5>
    ): SelectionExecutable<Tuple5<T1, T2, T3, T4, T5>> =
        returning0<Tuple5<T1, T2, T3, T4, T5>>(listOf<Selection<*>>(selection1, selection2, selection3, selection4, selection5), null)

    override fun <T1, T2, T3, T4, T5, T6> returning(
        selection1: Selection<T1>,
        selection2: Selection<T2>,
        selection3: Selection<T3>,
        selection4: Selection<T4>,
        selection5: Selection<T5>,
        selection6: Selection<T6>
    ): SelectionExecutable<Tuple6<T1, T2, T3, T4, T5, T6>> =
        returning0<Tuple6<T1, T2, T3, T4, T5, T6>>(listOf<Selection<*>>(selection1, selection2, selection3, selection4, selection5, selection6), null)

    override fun <T1, T2, T3, T4, T5, T6, T7> returning(
        selection1: Selection<T1>,
        selection2: Selection<T2>,
        selection3: Selection<T3>,
        selection4: Selection<T4>,
        selection5: Selection<T5>,
        selection6: Selection<T6>,
        selection7: Selection<T7>
    ): SelectionExecutable<Tuple7<T1, T2, T3, T4, T5, T6, T7>> =
        returning0<Tuple7<T1, T2, T3, T4, T5, T6, T7>>(
            listOf<Selection<*>>(selection1, selection2, selection3, selection4, selection5, selection6, selection7),
            null
        )

    override fun <T1, T2, T3, T4, T5, T6, T7, T8> returning(
        selection1: Selection<T1>,
        selection2: Selection<T2>,
        selection3: Selection<T3>,
        selection4: Selection<T4>,
        selection5: Selection<T5>,
        selection6: Selection<T6>,
        selection7: Selection<T7>,
        selection8: Selection<T8>
    ): SelectionExecutable<Tuple8<T1, T2, T3, T4, T5, T6, T7, T8>> =
        returning0<Tuple8<T1, T2, T3, T4, T5, T6, T7, T8>>(
            listOf<Selection<*>>(
                selection1, selection2, selection3, selection4,
                selection5, selection6, selection7, selection8
            ),
            null
        )

    override fun <T1, T2, T3, T4, T5, T6, T7, T8, T9> returning(
        selection1: Selection<T1>,
        selection2: Selection<T2>,
        selection3: Selection<T3>,
        selection4: Selection<T4>,
        selection5: Selection<T5>,
        selection6: Selection<T6>,
        selection7: Selection<T7>,
        selection8: Selection<T8>,
        selection9: Selection<T9>
    ): SelectionExecutable<Tuple9<T1, T2, T3, T4, T5, T6, T7, T8, T9>> =
        returning0<Tuple9<T1, T2, T3, T4, T5, T6, T7, T8, T9>>(
            listOf<Selection<*>>(
                selection1, selection2, selection3, selection4, selection5,
                selection6, selection7, selection8, selection9
            ),
            null
        )

    override fun <R> returning(mapper: TupleMapper<R>): SelectionExecutable<R> {
        Objects.requireNonNull(mapper, "mapper cannot be null")
        return returning0<R>(mapper.getSelections(), mapper)
    }

    private fun <R> returning0(
        selections: List<Selection<*>>,
        tupleCreator: TupleCreator<R>?
    ): SelectionExecutable<R> {
        validateMutable()
        val immutableSelections: List<Selection<*>> =
            Collections.unmodifiableList(ArrayList<Selection<*>>(selections))
        return object : SelectionExecutable<R> {
            override fun execute(con: Connection?): List<R> =
                sqlClient.connectionManager.execute(con) {
                    executeReturning(it, immutableSelections, tupleCreator)
                }

            override fun stream(con: Connection?): Stream<R> =
                execute(con).stream()
        }
    }

    class Assignment(
        val target: Target,
        val insertSource: Expression<*>?,
        val updateExpression: Expression<*>?,
        val role: Role
    )

    private class MaterializedResult<R>(
        val affectedRowCount: Int,
        val rows: List<R>
    )

    class Target private constructor(
        val table: Table<*>,
        val prop: ImmutableProp,
        val expr: PropExpressionImplementor<*>,
        val definition: ColumnDefinition?
    ) {

        fun columnNames(strategy: MetadataStrategy): Set<String> {
            val names = LinkedHashSet<String>()
            for (name in definition!!) {
                names.add(name)
            }
            return names
        }

        override fun equals(other: Any?): Boolean =
            other is Target && expr == other.expr

        override fun hashCode(): Int = expr.hashCode()

        override fun toString(): String = expr.toString()

        companion object {

            @JvmStatic
            fun of(expression: PropExpression<*>, strategy: MetadataStrategy): Target {
                if (expression !is PropExpressionImplementor<*>) {
                    throw IllegalArgumentException("The target must be a property expression")
                }
                val implementor = expression as PropExpressionImplementor<*>
                var targetTable = implementor.table
                val parent: Table<*>?
                var prop: ImmutableProp?
                if (targetTable is TableImplementor<*>) {
                    parent = targetTable.parent
                    prop = targetTable.joinProp
                } else {
                    parent = (targetTable as TableProxy<*>).__parent()
                    prop = (targetTable as TableProxy<*>).__prop()
                }
                val finalProp: ImmutableProp
                if (parent != null && prop != null && implementor.prop.isId) {
                    targetTable = parent
                    finalProp = prop!!
                } else {
                    finalProp = implementor.prop
                }
                val partial = implementor.getPartial(strategy)
                val definition: ColumnDefinition? = partial ?: finalProp.getStorage<ColumnDefinition>(strategy)
                return Target(targetTable, finalProp, implementor, definition)
            }
        }
    }

    @Suppress("UNCHECKED_CAST")
    private class NativeSqlExpression<T>(
        rawType: Class<*>,
        private val sql: String
    ) : ExpressionImplementor<T>, Ast {

        override val type: Class<T> = rawType as Class<T>

        override fun precedence(): Int = 0

        override fun accept(visitor: AstVisitor) {
        }

        override fun renderTo(builder: AbstractSqlBuilder<*>) {
            builder.sql(sql)
        }

        override fun hasVirtualPredicate(): Boolean = false

        override fun resolveVirtualPredicate(ctx: AstContext): Ast = this
    }

    private class MaterializedExpression<T>(
        private val raw: ExpressionImplementor<T>,
        private val replacements: Map<*, *>
    ) : AbstractExpression<T>() {

        override val type: Class<T>
            get() = raw.type

        override fun precedence(): Int = raw.precedence()

        override fun accept(visitor: AstVisitor) {
            val ctx = visitor.astContext
            ctx.pushMutationExpressionMap(replacements)
            try {
                (raw as Ast).accept(visitor)
            } finally {
                ctx.popMutationExpressionMap()
            }
        }

        override fun renderTo(builder: AbstractSqlBuilder<*>) {
            builder.pushMutationExpressionMap(replacements)
            try {
                (raw as Ast).renderTo(builder)
            } finally {
                builder.popMutationExpressionMap()
            }
        }

        override fun determineHasVirtualPredicate(): Boolean = false

        override fun onResolveVirtualPredicate(ctx: AstContext): Ast = this
    }

    private class MaterializedPredicate(
        private val raw: PredicateImplementor,
        private val replacements: Map<*, *>
    ) : AbstractPredicate() {

        override fun precedence(): Int = raw.precedence()

        override fun accept(visitor: AstVisitor) {
            val ctx = visitor.astContext
            ctx.pushMutationExpressionMap(replacements)
            try {
                (raw as Ast).accept(visitor)
            } finally {
                ctx.popMutationExpressionMap()
            }
        }

        override fun renderTo(builder: AbstractSqlBuilder<*>) {
            builder.pushMutationExpressionMap(replacements)
            try {
                (raw as Ast).renderTo(builder)
            } finally {
                builder.popMutationExpressionMap()
            }
        }

        override fun determineHasVirtualPredicate(): Boolean = false

        override fun onResolveVirtualPredicate(ctx: AstContext): Ast = this
    }

    private inner class AnalysisAst : TypedQueryImplementor {

        override fun getSelections(): List<Selection<*>> = Collections.emptyList()

        override fun getSqlClient(): JSqlClientImplementor =
            this@AbstractInsertFromSelectImpl.sqlClient

        override fun accept(visitor: AstVisitor) {
            acceptForAnalysis(visitor)
        }

        override fun renderTo(builder: AbstractSqlBuilder<*>) {
            renderMutation(builder.assertSimple(), null)
        }

        override fun hasVirtualPredicate(): Boolean = false

        override fun resolveVirtualPredicate(ctx: AstContext): Ast = this
    }
}
