package org.babyfish.jimmer.sql.ast.impl.mutation

import org.babyfish.jimmer.meta.ImmutableProp
import org.babyfish.jimmer.meta.LogicalDeletedInfo
import org.babyfish.jimmer.sql.association.meta.AssociationType
import org.babyfish.jimmer.sql.ast.impl.AstContext
import org.babyfish.jimmer.sql.ast.impl.TupleImplementor
import org.babyfish.jimmer.sql.ast.impl.Variables
import org.babyfish.jimmer.sql.ast.impl.render.AbstractSqlBuilder
import org.babyfish.jimmer.sql.ast.impl.render.BatchSqlBuilder
import org.babyfish.jimmer.sql.ast.impl.render.ComparisonPredicates
import org.babyfish.jimmer.sql.ast.impl.value.GetterMetadata
import org.babyfish.jimmer.sql.ast.impl.value.ValueGetter
import org.babyfish.jimmer.sql.ast.mutation.AffectedTable
import org.babyfish.jimmer.sql.ast.mutation.QueryReason
import org.babyfish.jimmer.sql.ast.tuple.Tuple2
import org.babyfish.jimmer.sql.dialect.Dialect
import org.babyfish.jimmer.sql.meta.JoinTableFilterInfo
import org.babyfish.jimmer.sql.meta.MetadataStrategy
import org.babyfish.jimmer.sql.meta.MiddleTable
import org.babyfish.jimmer.sql.runtime.ExceptionTranslator
import org.babyfish.jimmer.sql.runtime.ExecutionPurpose
import org.babyfish.jimmer.sql.runtime.Executor
import org.babyfish.jimmer.sql.runtime.JSqlClientImplementor
import org.babyfish.jimmer.sql.runtime.MutationPath
import org.babyfish.jimmer.sql.runtime.Reader
import org.babyfish.jimmer.sql.runtime.ScalarProvider
import org.babyfish.jimmer.sql.runtime.SqlBuilder
import java.sql.BatchUpdateException
import java.sql.Connection
import java.sql.ResultSet
import java.sql.SQLException
import java.util.ArrayList
import java.util.Collections
import java.util.LinkedHashSet

class MiddleTableOperator(
    sqlClient: JSqlClientImplementor,
    con: Connection?,
    batchForbidden: Boolean,
    exceptionTranslator: ExceptionTranslator<*>?,
    maxCommandJoinCount: Int,
    path: MutationPath,
    trigger: MutationTrigger?,
    affectedRowCountMap: Map<AffectedTable, Int>,
    parent: ChildTableOperator?,
    isSourceLogicalDeleted: Boolean
) : AbstractAssociationOperator(sqlClient, con, batchForbidden, exceptionTranslator) {

    private val path: MutationPath

    private val trigger: MutationTrigger?

    @JvmField
    val affectedRowCount: MutableMap<AffectedTable, Int>

    val middleTable: MiddleTable

    private val sourceGetters: List<ValueGetter>

    private val targetGetters: List<ValueGetter>

    private val referenceGetters: List<ValueGetter>

    private val getters: List<ValueGetter>

    private val disconnectingType: DisconnectingType

    private val queryReason: QueryReason

    private val parent: ChildTableOperator?

    private val alias: String?

    constructor(ctx: SaveContext, isSourceLogicalDeleted: Boolean) : this(
        ctx.options.sqlClient,
        ctx.con,
        ctx.options.isBatchForbidden,
        ctx.options.exceptionTranslator,
        ctx.options.maxCommandJoinCount,
        ctx.path,
        ctx.trigger,
        ctx.affectedRowCountMap,
        null,
        isSourceLogicalDeleted
    )

    private constructor(parent: ChildTableOperator, ctx: DeleteContext) : this(
        ctx.options.sqlClient,
        ctx.con,
        ctx.options.isBatchForbidden,
        ctx.options.exceptionTranslator,
        ctx.options.maxCommandJoinCount,
        ctx.path,
        ctx.trigger,
        ctx.affectedRowCountMap,
        parent,
        parent.disconnectingType == DisconnectingType.LOGICAL_DELETE
    )

    init {
        var associationProp = path.prop
        var inverse = false
        if (associationProp != null) {
            val mappedBy = associationProp.mappedBy
            if (mappedBy != null) {
                associationProp = mappedBy
                inverse = true
            }
        } else {
            val backProp = path.backProp!!
            val mappedBy = backProp.mappedBy
            if (mappedBy != null) {
                associationProp = mappedBy
            } else {
                associationProp = backProp
                inverse = true
            }
        }
        val associationPropValue = associationProp!!
        val strategy = sqlClient.metadataStrategy
        this.path = path
        this.trigger = trigger
        @Suppress("UNCHECKED_CAST")
        this.affectedRowCount = affectedRowCountMap as MutableMap<AffectedTable, Int>

        val mt: MiddleTable
        val sg: List<ValueGetter>
        val tg: List<ValueGetter>
        if (inverse) {
            mt = associationPropValue.getStorage<MiddleTable>(strategy)!!.inverse
            val associationType = AssociationType.of(associationPropValue)
            sg = ValueGetter.valueGetters(sqlClient, associationType.targetProp)
            tg = ValueGetter.valueGetters(sqlClient, associationType.sourceProp)
        } else {
            mt = associationPropValue.getStorage<MiddleTable>(strategy)!!
            val associationType = AssociationType.of(associationPropValue)
            sg = ValueGetter.valueGetters(sqlClient, associationType.sourceProp)
            tg = ValueGetter.valueGetters(sqlClient, associationType.targetProp)
        }
        this.middleTable = mt
        this.sourceGetters = sg
        this.targetGetters = tg

        val disconnectingType: DisconnectingType = when {
            mt.logicalDeletedInfo == null -> DisconnectingType.PHYSICAL_DELETE
            mt.isDeletedWhenEndpointIsLogicallyDeleted -> DisconnectingType.PHYSICAL_DELETE
            parent != null && parent.disconnectingType == DisconnectingType.PHYSICAL_DELETE ->
                DisconnectingType.PHYSICAL_DELETE
            path.parent!!.type.logicalDeletedInfo == null -> DisconnectingType.PHYSICAL_DELETE
            !isSourceLogicalDeleted -> DisconnectingType.PHYSICAL_DELETE
            mt.isCascadeDeletedBySource || mt.columnDefinition.isForeignKey ->
                DisconnectingType.LOGICAL_DELETE
            else -> DisconnectingType.LOGICAL_DELETE
        }
        this.disconnectingType = disconnectingType

        var queryReason = QueryReason.NONE
        if (trigger != null) {
            queryReason = QueryReason.TRIGGER
        } else if (parent != null && !sqlClient.dialect.isTableOfSubQueryMutable()) {
            queryReason = QueryReason.CANNOT_MUTATE_TABLE_OF_SUB_QUERY
        } else if (parent != null && parent.mutationSubQueryDepth >= maxCommandJoinCount) {
            queryReason = QueryReason.TOO_DEEP
        } else if (!sqlClient.dialect.isUpsertSupported()) {
            queryReason = QueryReason.UPSERT_NOT_SUPPORTED
        } else if (disconnectingType.isDelete()) {
            if (sg.size > 1 && !sqlClient.dialect.isTupleSupported()) {
                queryReason = QueryReason.TUPLE_IS_UNSUPPORTED
            }
        }
        this.queryReason = queryReason

        this.referenceGetters = ValueGetter.tupleGetters(sg, tg)
        val getters = ArrayList<ValueGetter>(referenceGetters)
        if (mt.logicalDeletedInfo != null) {
            getters.add(DeletedGetter())
        }
        if (mt.filterInfo != null) {
            getters.add(FilterGetter())
        }
        this.getters = getters
        this.parent = parent
        this.alias = if (parent != null) "tb_1_" else null
    }

    fun append(idPairs: IdPairs) {
        connect(idPairs)
        val trigger = trigger
        if (trigger != null) {
            for (idTuple in idPairs.tuples()) {
                fireInsert(idTuple._1, idTuple._2)
            }
        }
    }

    fun merge(idPairs: IdPairs) {
        merge(idPairs, false)
    }

    fun merge(idPairs: IdPairs, forceCheckingExistence: Boolean) {
        if (!forceCheckingExistence && queryReason == QueryReason.NONE) {
            val rowCounts = connectIfNecessary(idPairs)
            var index = 0
            val trigger = trigger
            for (idTuple in idPairs.tuples()) {
                if (rowCounts[index++] != 0) {
                    if (trigger != null) {
                        fireInsert(idTuple._1, idTuple._2)
                    }
                }
            }
            return
        }
        val existingIdTuples = findByTuples(
            idPairs.tuples(),
            if (queryReason != QueryReason.NONE) {
                queryReason
            } else {
                QueryReason.NO_MORE_UNIQUE_CONSTRAINTS_REQUIRED
            }
        )
        val insertingIdTuples =
            ArrayList<Tuple2<Any?, Any?>>(idPairs.tuples().size - existingIdTuples.size)
        for (idTuple in idPairs.tuples()) {
            if (!existingIdTuples.contains(idTuple)) {
                insertingIdTuples.add(idTuple)
            }
        }
        append(IdPairs.of(insertingIdTuples))
    }

    fun delete(idPairs: IdPairs) {
        val trigger = trigger
        if (trigger == null) {
            disconnect(idPairs)
            return
        }
        var idTuples = idPairs.tuples()
        idTuples = findByTuples(idTuples, null)
        for (idTuple in idTuples) {
            fireDelete(idTuple._1, idTuple._2)
        }
        disconnect(idPairs)
    }

    fun replace(idPairs: IdPairs.Retain) {
        val trigger = trigger
        if (trigger == null && isUpsertUsed()) {
            disconnectExcept(idPairs)
            connectIfNecessary(idPairs)
            return
        }
        var idTuples = idPairs.tuples()
        if (idTuples !is Set<*>) {
            idTuples = LinkedHashSet(idTuples)
        }
        val sourceIds = LinkedHashSet<Any?>()
        for (tuple in idPairs.entries()) {
            sourceIds.add(tuple._1)
        }
        val existingIdTuples = find(sourceIds)
        val insertingIdTuples = ArrayList<Tuple2<Any?, Any?>>()
        val deletingIdTuples = ArrayList<Tuple2<Any?, Any?>>()
        for (idTuple in idTuples) {
            if (!existingIdTuples.contains(idTuple)) {
                insertingIdTuples.add(idTuple)
            }
        }
        for (existingIdTuple in existingIdTuples) {
            if (!idTuples.contains(existingIdTuple)) {
                deletingIdTuples.add(existingIdTuple)
            }
        }
        disconnect(IdPairs.of(deletingIdTuples))
        connect(IdPairs.of(insertingIdTuples))
        if (trigger != null) {
            for (idTuple in insertingIdTuples) {
                fireInsert(idTuple._1, idTuple._2)
            }
            for (idTuple in deletingIdTuples) {
                fireDelete(idTuple._1, idTuple._2)
            }
        }
    }

    fun find(ids: Collection<Any?>): Set<Tuple2<Any?, Any?>> {
        if (ids.isEmpty()) {
            return Collections.emptySet()
        }
        val builder = SqlBuilder(AstContext(sqlClient))
        builder.enter(AbstractSqlBuilder.ScopeType.SELECT)
        if (ids.size > 1) {
            for (getter in sourceGetters) {
                builder.separator().sql(getter)
            }
        }
        for (getter in targetGetters) {
            builder.separator().sql(getter)
        }
        builder.leave()
        builder
            .sql(" from ").sql(middleTable.tableName)
            .enter(AbstractSqlBuilder.ScopeType.WHERE)
        ComparisonPredicates.renderIn(
            false,
            sourceGetters,
            ids,
            builder
        )
        addLogicalDeletedPredicate(builder)
        addFilterPredicate(builder)
        builder.leave()
        return find(
            if (ids.size == 1) ids.iterator().next() else null,
            builder,
            null
        )
    }

    fun findByTuples(
        idTuples: Collection<Tuple2<Any?, Any?>>,
        optionalQueryReason: QueryReason?
    ): Set<Tuple2<Any?, Any?>> {
        if (idTuples.isEmpty()) {
            return Collections.emptySet()
        }
        val builder = SqlBuilder(AstContext(sqlClient))
        builder.enter(AbstractSqlBuilder.ScopeType.SELECT)
        if (idTuples.size > 1) {
            for (getter in sourceGetters) {
                builder.separator().sql(getter)
            }
        }
        for (getter in targetGetters) {
            builder.separator().sql(getter)
        }
        builder.leave()
        builder
            .sql(" from ").sql(middleTable.tableName)
            .enter(AbstractSqlBuilder.ScopeType.WHERE)
        val rows = ArrayList<TupleImplementor>(idTuples.size)
        for (tuple in idTuples) {
            val arr = arrayOfNulls<Any?>(getters.size)
            var index = 0
            val a = tuple._1
            val b = tuple._2
            if (a is TupleImplementor) {
                index += a.copyTo(arr, 0)
            } else {
                arr[index++] = a
            }
            if (b is TupleImplementor) {
                b.copyTo(arr, 0)
            } else {
                arr[index] = b
            }
            rows.add(Tuples.valueOf(arr))
        }
        ComparisonPredicates.renderIn(
            false,
            referenceGetters,
            rows,
            builder
        )
        addLogicalDeletedPredicate(builder)
        addFilterPredicate(builder)
        builder.leave()
        return find(
            if (idTuples.size == 1) idTuples.iterator().next()._1 else null,
            builder,
            optionalQueryReason
        )
    }

    private fun find(args: DisconnectionArgs): Set<Tuple2<Any?, Any?>> {
        val deletedIds = args.deletedIds
        if (deletedIds != null && args.caller === parent) {
            return find(deletedIds)
        }
        if (args.isEmpty()) {
            return Collections.emptySet()
        }
        val builder = SqlBuilder(AstContext(sqlClient))
        builder.enter(AbstractSqlBuilder.ScopeType.SELECT)
        for (getter in referenceGetters) {
            builder.separator().sql("tb_1_.").sql(getter)
        }
        builder.leave()
        builder.sql(" from ").sql(middleTable.tableName).sql(" tb_1_")
        builder.sql(" inner join ")
            .sql(parent!!.ctx.path.type.getTableName(sqlClient.metadataStrategy))
            .sql(" tb_2_ on ")
        builder.enter(AbstractSqlBuilder.ScopeType.AND)
        val size = sourceGetters.size
        for (i in 0 until size) {
            builder.separator().sql("tb_1_.").sql(sourceGetters[i])
                .sql(" = tb_2_.")
                .sql(parent.targetGetters[i])
        }
        builder.leave()
        builder.enter(AbstractSqlBuilder.ScopeType.WHERE)
        parent.addPredicates(builder, args, 2)
        builder.leave()
        return find(null, builder, null)
    }

    @Suppress("UNCHECKED_CAST")
    private fun find(
        onlyOneSourceId: Any?,
        builder: SqlBuilder,
        optionalQueryReason: QueryReason?
    ): Set<Tuple2<Any?, Any?>> {
        val tuple = builder.build()
        val sourceIdReader: Reader<Any?>?
        val targetIdReader: Reader<Any?>
        val prop = path.prop
        if (prop != null) {
            if (onlyOneSourceId == null) {
                sourceIdReader = sqlClient.getReader(prop.declaringType.idProp) as Reader<Any?>
            } else {
                sourceIdReader = null
            }
            targetIdReader = sqlClient.getReader(prop.targetType.idProp) as Reader<Any?>
        } else {
            val backProp = path.backProp!!
            if (onlyOneSourceId == null) {
                sourceIdReader = sqlClient.getReader(backProp.targetType.idProp) as Reader<Any?>
            } else {
                sourceIdReader = null
            }
            targetIdReader = sqlClient.getReader(backProp.declaringType.idProp) as Reader<Any?>
        }
        return sqlClient.executor.execute(
            Executor.Args<Set<Tuple2<Any?, Any?>>>(
                sqlClient,
                con,
                tuple._1,
                tuple._2,
                tuple._3,
                ExecutionPurpose.command(
                    optionalQueryReason ?: queryReason
                ),
                exceptionTranslator,
                null
            ) { stmt, _ ->
                val ctx = Reader.Context(null, sqlClient)
                val idTuples = LinkedHashSet<Tuple2<Any?, Any?>>()
                stmt.executeQuery().use { rs ->
                    while (rs.next()) {
                        ctx.resetCol()
                        val sourceId = if (sourceIdReader != null) {
                            sourceIdReader.read(rs, ctx)
                        } else {
                            onlyOneSourceId
                        }
                        val targetId = targetIdReader.read(rs, ctx)
                        idTuples.add(Tuple2(sourceId, targetId))
                    }
                }
                idTuples
            }
        )
    }

    fun connect(idPairs: IdPairs) {
        if (idPairs.tuples().isEmpty()) {
            return
        }
        val builder = BatchSqlBuilder(sqlClient)
        builder.sql("insert into ").sql(middleTable.tableName).enter(AbstractSqlBuilder.ScopeType.TUPLE)
        for (getter in getters) {
            builder.separator().sql(getter)
        }
        builder.leave()
        builder.sql(" values").enter(AbstractSqlBuilder.ScopeType.TUPLE)
        for (getter in getters) {
            builder.separator().variable(getter)
        }
        builder.leave()
        val rowCount = execute(
            builder,
            idPairs.tuples()
        ) { ex, ctx -> translateConnectException(ex, ctx, idPairs.tuples()) }
        AffectedRows.add(affectedRowCount, path, rowCount)
    }

    fun connectIfNecessary(idPairs: IdPairs): IntArray {
        if (idPairs.tuples().isEmpty()) {
            return EMPTY_ROW_COUNTS
        }
        val builder = BatchSqlBuilder(sqlClient)
        sqlClient.dialect.upsert(UpsertContextImpl(builder))
        val rowCounts = executeImpl(
            builder,
            idPairs.tuples()
        ) { ex, args -> translateConnectException(ex, args, idPairs.tuples()) }
        AffectedRows.add(affectedRowCount, path, sumRowCount(rowCounts))
        return rowCounts
    }

    fun disconnect(idPairs: IdPairs) {
        if (idPairs.isEmpty()) {
            return
        }
        val builder = BatchSqlBuilder(sqlClient)
        addOperation(builder, true)
        builder.enter(AbstractSqlBuilder.ScopeType.WHERE)
        for (getter in referenceGetters) {
            builder.separator()
                .sql(getter)
                .sql(" = ")
                .variable(getter)
        }
        addLogicalDeletedPredicate(builder)
        addFilterPredicate(builder)
        builder.leave()
        val rowCount = execute(builder, idPairs.tuples(), null)
        AffectedRows.add(affectedRowCount, path, rowCount)
    }

    fun disconnect(ids: Collection<Any?>) {
        disconnect(DisconnectionArgs.delete(ids, null).withTrigger(true))
    }

    fun disconnect(args: DisconnectionArgs) {
        if (args.isEmpty() || disconnectingType == DisconnectingType.NONE) {
            return
        }
        if (queryReason != QueryReason.TUPLE_IS_UNSUPPORTED && queryReason != QueryReason.NONE) {
            val tuples = find(args)
            disconnect(IdPairs.of(tuples))
            if (args.fireEvents && trigger != null) {
                for (tuple in tuples) {
                    fireDelete(tuple._1, tuple._2)
                }
            }
            return
        }
        if (targetGetters.size == 1 &&
            sqlClient.dialect.isAnyEqualityOfArraySupported()
        ) {
            val builder = BatchSqlBuilder(sqlClient)
            addOperation(builder, false)
            builder.enter(AbstractSqlBuilder.ScopeType.WHERE)
            addPredicate(builder, parent, args)
            addLogicalDeletedPredicate(builder)
            addFilterPredicate(builder)
            builder.leave()
            val deletedIds = args.deletedIds
            val rowCount = execute(
                builder,
                if (deletedIds != null) deletedIds else args.retainedIdPairs!!.entries(),
                null
            )
            AffectedRows.add(affectedRowCount, path, rowCount)
            return
        }
        val builder = SqlBuilder(AstContext(sqlClient))
        addOperation(builder, false)
        builder.enter(AbstractSqlBuilder.ScopeType.WHERE)
        addPredicate(builder, parent, args)
        addLogicalDeletedPredicate(builder)
        addFilterPredicate(builder)
        builder.leave()
        val rowCount = execute(builder)
        AffectedRows.add(affectedRowCount, path, rowCount)
    }

    fun disconnectExcept(idPairs: IdPairs.Retain) {
        val entries = idPairs.entries()
        if (entries.isEmpty()) {
            return
        }
        if (idPairs.entries().size == 1) {
            val entry = entries.iterator().next()
            disconnectExceptBySimpleInPredicate(entry._1, entry._2)
        } else if (targetGetters.size == 1 && sqlClient.dialect.isAnyEqualityOfArraySupported()) {
            disconnectExceptByBatch(idPairs)
        } else {
            disconnectExceptByComplexInPredicate(idPairs)
        }
    }

    private fun disconnectExceptByBatch(idPairs: IdPairs) {
        val builder = BatchSqlBuilder(sqlClient)
        addOperation(builder, false)
        builder.enter(AbstractSqlBuilder.ScopeType.WHERE)
        ExclusiveIdPairPredicates.addPredicates(
            builder,
            sourceGetters,
            targetGetters
        )
        addLogicalDeletedPredicate(builder)
        addFilterPredicate(builder)
        builder.leave()
        val rowCount = execute(builder, idPairs.entries(), null)
        AffectedRows.add(affectedRowCount, path, rowCount)
    }

    private fun disconnectExceptBySimpleInPredicate(
        sourceId: Any?,
        targetIds: Collection<Any?>
    ) {
        val astContext = AstContext(sqlClient)
        val builder = SqlBuilder(astContext)
        addOperation(builder, false)
        builder.enter(AbstractSqlBuilder.ScopeType.WHERE)
        ExclusiveIdPairPredicates.addPredicates(
            builder,
            sourceGetters,
            targetGetters,
            sourceId,
            targetIds
        )
        addLogicalDeletedPredicate(builder)
        addFilterPredicate(builder)
        builder.leave()
        val rowCount = execute(builder)
        AffectedRows.add(affectedRowCount, path, rowCount)
    }

    private fun disconnectExceptByComplexInPredicate(idPairs: IdPairs) {
        val builder = SqlBuilder(AstContext(sqlClient))
        addOperation(builder, false)
        builder.enter(AbstractSqlBuilder.ScopeType.WHERE)
        ExclusiveIdPairPredicates.addPredicates(
            builder,
            sourceGetters,
            targetGetters,
            idPairs
        )
        addLogicalDeletedPredicate(builder)
        addFilterPredicate(builder)
        builder.leave()
        val rowCount = execute(builder)
        AffectedRows.add(affectedRowCount, path, rowCount)
    }

    private fun addAlias(builder: AbstractSqlBuilder<*>) {
        if (sqlClient.dialect.isDeleteNeedsAsKeyword()) {
            builder.sql(" as ")
        } else {
            builder.sql(" ")
        }
        builder.sql(alias!!)
    }

    private fun logicSetters(builder: AbstractSqlBuilder<*>) {
        builder.enter(AbstractSqlBuilder.ScopeType.SET)
        builder.logicalDeleteAssignment(
            middleTable.logicalDeletedInfo!!,
            null,
            null
        )
        builder.leave()
    }

    private fun addOperation(builder: AbstractSqlBuilder<*>, ignoreAlias: Boolean) {
        if (disconnectingType == DisconnectingType.LOGICAL_DELETE) {
            builder.sql("update ")
            if (!ignoreAlias && alias != null && sqlClient.dialect.isUpdateAliasRequired()) {
                builder.sql(alias)
                logicSetters(builder)
                builder.sql(" from ")
            }

            builder.sql(middleTable.tableName)

            if (!ignoreAlias && alias != null) {
                builder.sql(" ")
                builder.sql(alias)
            }

            if (!sqlClient.dialect.isUpdateAliasRequired()) {
                logicSetters(builder)
            }
        } else {
            builder.sql("delete")
            if (!ignoreAlias && alias != null && sqlClient.dialect.isDeletedAliasRequired()) {
                addAlias(builder)
            }
            builder.sql(" from ")
            builder.sql(middleTable.tableName)
            if (!ignoreAlias && alias != null) {
                addAlias(builder)
            }
        }
    }

    private fun addPredicate(
        builder: AbstractSqlBuilder<*>,
        parent: ChildTableOperator?,
        args: DisconnectionArgs
    ) {
        if (parent == null) {
            val deletedIds = args.deletedIds
            if (deletedIds != null) {
                if (builder is BatchSqlBuilder) {
                    val batchSqlBuilder = builder
                    val size = sourceGetters.size
                    builder.enter(
                        if (size == 1) AbstractSqlBuilder.ScopeType.NULL else AbstractSqlBuilder.ScopeType.AND
                    )
                    for (sourceGetter in sourceGetters) {
                        batchSqlBuilder.separator()
                            .sql(sourceGetter)
                            .sql(" = ")
                            .variable(sourceGetter)
                    }
                    builder.leave()
                } else {
                    ComparisonPredicates.renderIn(
                        false,
                        sourceGetters,
                        deletedIds,
                        builder.assertSimple()
                    )
                }
            } else {
                disconnect(args.retainedIdPairs!!)
            }
            return
        }
        builder.sql("exists ")
        builder.enter(AbstractSqlBuilder.ScopeType.SUB_QUERY)
        builder.sql("select * from ")
        builder.sql(
            path.parent!!.type
                .getTableName(sqlClient.metadataStrategy)
        )
        builder.sql(" tb_2_")
        builder.enter(AbstractSqlBuilder.ScopeType.WHERE)
        val size = sourceGetters.size
        builder.enter(
            if (size == 1) AbstractSqlBuilder.ScopeType.NULL else AbstractSqlBuilder.ScopeType.AND
        )
        for (i in 0 until size) {
            builder.separator()
            builder.sql("tb_1_.")
            builder.sql(sourceGetters[i])
            builder.sql(" = ")
            builder.sql("tb_2_.")
            builder.sql(parent.targetGetters[i])
        }
        builder.leave()
        parent.addPredicates(builder, args, 2)
        builder.leave()
        builder.leave()
    }

    private fun addLogicalDeletedPredicate(builder: AbstractSqlBuilder<*>) {
        if (disconnectingType != DisconnectingType.LOGICAL_DELETE) {
            return
        }
        val logicalDeletedInfo = middleTable.logicalDeletedInfo ?: return
        builder.separator()
        when (val action = logicalDeletedInfo.action) {
            is LogicalDeletedInfo.Action.Eq -> {
                val value = Variables.process(
                    action.value,
                    logicalDeletedInfo.type,
                    builder.sqlClient()
                )
                builder.sql(logicalDeletedInfo.columnName ?: "null")
                builder.sql(" = ")
                builder.rawVariable(value)
            }
            is LogicalDeletedInfo.Action.Ne -> {
                val value = Variables.process(
                    action.value,
                    logicalDeletedInfo.type,
                    builder.sqlClient()
                )
                builder.sql(logicalDeletedInfo.columnName ?: "null")
                builder.sql(" <> ")
                builder.rawVariable(value)
            }
            is LogicalDeletedInfo.Action.IsNull -> {
                builder.sql(logicalDeletedInfo.columnName ?: "null")
                builder.sql(" is null")
            }
            is LogicalDeletedInfo.Action.IsNotNull -> {
                builder.sql(logicalDeletedInfo.columnName ?: "null")
                builder.sql(" is not null")
            }
            else -> {}
        }
    }

    private fun addFilterPredicate(builder: AbstractSqlBuilder<*>) {
        val filterInfo = middleTable.filterInfo ?: return
        builder.separator()
        builder.sql(filterInfo.columnName)
        if (filterInfo.values.size == 1) {
            builder.sql(" = ")
            builder.rawVariable(filterInfo.values[0])
        } else {
            builder.sql(" in ")
            builder.enter(AbstractSqlBuilder.ScopeType.LIST)
            for (value in filterInfo.values) {
                builder.separator()
                builder.rawVariable(value)
            }
            builder.leave()
        }
    }

    private fun isUpsertUsed(): Boolean {
        val dialect = sqlClient.dialect
        return dialect.isUpsertSupported() && trigger == null
    }

    private inner class UpsertContextImpl(
        private val builder: BatchSqlBuilder
    ) : Dialect.UpsertContext {

        override fun hasUpdatedColumns(): Boolean =
            false

        override fun hasUpdateCondition(): Boolean =
            false

        override fun hasGeneratedId(): Boolean =
            false

        override fun isFakeUpdateRequired(): Boolean =
            false

        override fun isUpdateIgnored(): Boolean =
            true

        override fun isComplete(): Boolean =
            true

        override fun isIdInteger(): Boolean =
            false

        override fun hasConflictPredicate(): Boolean =
            false

        override fun getConflictGetters(): List<ValueGetter> =
            getters

        override fun sql(sql: String): Dialect.UpsertContext {
            builder.sql(sql)
            return this
        }

        override fun sql(getter: ValueGetter): Dialect.UpsertContext {
            builder.sql(getter)
            return this
        }

        override fun enter(type: AbstractSqlBuilder.ScopeType): Dialect.UpsertContext {
            builder.enter(type)
            return this
        }

        override fun separator(): Dialect.UpsertContext {
            builder.separator()
            return this
        }

        override fun leave(): Dialect.UpsertContext {
            builder.leave()
            return this
        }

        override fun appendTableName(): Dialect.UpsertContext {
            builder.sql(middleTable.tableName)
            return this
        }

        override fun appendInsertedColumns(prefix: String): Dialect.UpsertContext {
            for (getter in getters) {
                builder.separator().sql(prefix).sql(getter)
            }
            return this
        }

        override fun appendConflictColumns(): Dialect.UpsertContext {
            for (getter in getters) {
                builder.separator().sql(getter)
            }
            return this
        }

        override fun appendConflictPredicate(alias: String?): Dialect.UpsertContext =
            this

        override fun appendInsertingValues(): Dialect.UpsertContext {
            for (getter in getters) {
                builder.separator().variable(getter)
            }
            return this
        }

        override fun appendUpdatingAssignments(
            targetPrefix: String,
            targetSuffix: String,
            sourcePrefix: String,
            sourceSuffix: String
        ): Dialect.UpsertContext =
            this

        override fun appendFakeUpdateAssignment(
            targetPrefix: String,
            targetSuffix: String
        ): Dialect.UpsertContext {
            val getter = getters[0]
            builder.sql(Dialect.FAKE_UPDATE_COMMENT)
                .sql(" ")
                .sql(getter)
                .sql(" = ")
                .sql(targetPrefix)
                .sql(getter)
                .sql(targetSuffix)
            return this
        }

        override fun appendConditionalUpdatingAssignments(
            sourcePrefix: String,
            sourceSuffix: String,
            valuePrefix: String,
            valueSuffix: String
        ): Dialect.UpsertContext =
            this

        override fun appendUpdateCondition(
            targetPrefix: String,
            targetSuffix: String,
            sourcePrefix: String,
            sourceSuffix: String
        ): Dialect.UpsertContext =
            this

        override fun appendGeneratedId(): Dialect.UpsertContext =
            this

        override fun appendId(): Dialect.UpsertContext =
            this
    }

    private inner class DeletedGetter : ValueGetter, GetterMetadata {

        override fun get(value: Any?): Any? =
            middleTable.logicalDeletedInfo!!.allocateInitializedValue()

        override fun metadata(): GetterMetadata =
            this

        override val valueProp: ImmutableProp?
            get() = null

        override val columnName: String?
            get() = middleTable.logicalDeletedInfo!!.columnName

        override val isForeignKey: Boolean
            get() = false

        override val isNullable: Boolean
            get() = false

        override val isJson: Boolean
            get() = false

        override val hasDefaultValue: Boolean
            get() = false

        override val defaultValue: Any?
            get() = null

        override val sqlType: Class<*>?
            get() {
                val type = middleTable.logicalDeletedInfo!!.type
                @Suppress("UNCHECKED_CAST")
                val provider: ScalarProvider<*, *>? =
                    sqlClient.getScalarProvider<Any, Any>(type as Class<Any>)
                return provider?.sqlType ?: type
            }

        override val sqlTypeName: String?
            get() = throw UnsupportedOperationException()

        override fun renderTo(builder: AbstractSqlBuilder<*>) {
            builder.sql(middleTable.logicalDeletedInfo!!.columnName ?: "null")
        }
    }

    private inner class FilterGetter : ValueGetter, GetterMetadata {

        override fun get(value: Any?): Any? =
            middleTable.filterInfo!!.values[0]

        override fun metadata(): GetterMetadata =
            this

        override val valueProp: ImmutableProp?
            get() = null

        override val columnName: String?
            get() = middleTable.filterInfo!!.columnName

        override val isForeignKey: Boolean
            get() = false

        override val isNullable: Boolean
            get() = false

        override val isJson: Boolean
            get() = false

        override val hasDefaultValue: Boolean
            get() = false

        override val defaultValue: Any?
            get() = null

        override val sqlType: Class<*>?
            get() = String::class.java

        override val sqlTypeName: String?
            get() = throw UnsupportedOperationException()

        override fun renderTo(builder: AbstractSqlBuilder<*>) {
            builder.sql(middleTable.filterInfo!!.columnName)
        }
    }

    private fun fireInsert(sourceId: Any?, targetId: Any?) {
        val prop = path.prop
        if (prop != null) {
            trigger!!.insertMiddleTable(prop, sourceId, targetId)
        } else {
            trigger!!.insertMiddleTable(path.backProp!!, targetId, sourceId)
        }
    }

    private fun fireDelete(sourceId: Any?, targetId: Any?) {
        val prop = path.prop
        if (prop != null) {
            trigger!!.deleteMiddleTable(prop, sourceId, targetId)
        } else {
            trigger!!.deleteMiddleTable(path.backProp!!, targetId, sourceId)
        }
    }

    private fun translateConnectException(
        ex: SQLException,
        args: ExceptionTranslator.Args?,
        idTuples: Collection<Tuple2<Any?, Any?>>
    ): Exception? {
        val state = ex.sqlState
        if (state == null || !state.startsWith("23")) {
            return convertFinalException(ex, args)
        }
        val affectedRowCounts = if (ex is BatchUpdateException) {
            ex.updateCounts
        } else {
            SINGLE_ERROR_ROW_COUNTS
        }
        val investigator = MiddleTableInvestigator(
            ex,
            affectedRowCounts,
            Investigators.toInvestigatorSqlClient(sqlClient, args),
            con!!,
            path,
            idTuples
        )
        var investigatedException = investigator.investigate()
        if (investigatedException == null) {
            investigatedException = ex
        }
        return convertFinalException(investigatedException, args)
    }

    @Suppress("UNCHECKED_CAST")
    private fun convertFinalException(
        ex: Exception,
        args: ExceptionTranslator.Args?
    ): Exception? {
        val translator = exceptionTranslator ?: return ex
        return (translator as ExceptionTranslator<Exception>).translate(ex, args)
    }

    companion object {

        @JvmStatic
        fun propOf(parent: ChildTableOperator, prop: ImmutableProp): MiddleTableOperator =
            MiddleTableOperator(parent, parent.ctx.propOf(prop))

        @JvmStatic
        fun backPropOf(parent: ChildTableOperator, backProp: ImmutableProp): MiddleTableOperator =
            MiddleTableOperator(parent, parent.ctx.backPropOf(backProp))

        private val EMPTY_ROW_COUNTS = IntArray(0)

        private val SINGLE_ERROR_ROW_COUNTS = intArrayOf(-1)
    }
}
