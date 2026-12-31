package org.babyfish.jimmer.sql.ast.impl.mutation

import org.babyfish.jimmer.meta.ImmutableProp
import org.babyfish.jimmer.meta.PropId
import org.babyfish.jimmer.meta.TargetLevel
import org.babyfish.jimmer.runtime.DraftSpi
import org.babyfish.jimmer.sql.ast.impl.AstContext
import org.babyfish.jimmer.sql.ast.impl.Variables
import org.babyfish.jimmer.sql.ast.impl.value.PropertyGetter
import org.babyfish.jimmer.sql.exception.ExecutionException
import org.babyfish.jimmer.sql.runtime.ExecutionPurpose
import org.babyfish.jimmer.sql.runtime.Executor
import org.babyfish.jimmer.sql.runtime.JSqlClientImplementor
import org.babyfish.jimmer.sql.runtime.LogicalDeletedBehavior
import org.babyfish.jimmer.sql.runtime.Reader
import org.babyfish.jimmer.sql.runtime.SqlBuilder
import java.sql.ResultSet
import java.sql.SQLException
import java.util.Locale

object SaveReturningExecutor {

    @JvmStatic
    fun executeInsert(returning: SaveReturning, entities: EntityCollection<DraftSpi>): IntArray {
        if (entities.isEmpty()) {
            return IntArray(0)
        }
        val sqlClient = returning.ctx.options.sqlClient
        val builder = SqlBuilder(AstContext(sqlClient))
        sqlClient.dialect.insertReturning(SaveReturningInsertContext(returning, builder, entities))
        return execute(returning, builder, entities)
    }

    @JvmStatic
    fun executeUpdate(returning: SaveReturning, entities: EntityCollection<DraftSpi>): IntArray {
        if (entities.isEmpty()) {
            return IntArray(0)
        }
        val sqlClient = returning.ctx.options.sqlClient
        val builder = SqlBuilder(AstContext(sqlClient))
        sqlClient.dialect.updateByValues(SaveReturningUpdateContext(returning, builder, entities))
        return execute(returning, builder, entities)
    }

    @JvmStatic
    fun executeUpsert(returning: SaveReturning, entities: EntityCollection<DraftSpi>): IntArray {
        if (entities.isEmpty()) {
            return IntArray(0)
        }
        val sqlClient = returning.ctx.options.sqlClient
        val builder = SqlBuilder(AstContext(sqlClient))
        sqlClient.dialect.upsert(SaveReturningUpsertContext(returning, builder, entities))
        return execute(returning, builder, entities)
    }

    private fun execute(
        returning: SaveReturning,
        builder: SqlBuilder,
        entities: EntityCollection<DraftSpi>
    ): IntArray {
        val sqlClient = returning.ctx.options.sqlClient
        val tuple = builder.build()
        return sqlClient.executor.execute(
            Executor.Args<IntArray>(
                sqlClient,
                returning.ctx.con,
                tuple._1,
                tuple._2,
                tuple._3,
                ExecutionPurpose.MUTATE,
                returning.ctx.options.exceptionTranslator,
                null
            ) { stmt, _ ->
                stmt.execute()
                stmt.resultSet!!.use { rs ->
                    read(returning, rs, entities)
                }
            }
        )
    }

    @Throws(SQLException::class)
    private fun read(
        returning: SaveReturning,
        rs: ResultSet,
        entities: EntityCollection<DraftSpi>
    ): IntArray {
        val rowCounts = IntArray(entities.size)
        val readerContext = Reader.Context(null, returning.ctx.options.sqlClient)
        when (returning.matchMode) {
            SaveReturningMatchMode.ORDER -> readByOrder(returning, rs, entities, rowCounts, readerContext)
            SaveReturningMatchMode.ID, SaveReturningMatchMode.KEY ->
                readByKey(returning, rs, entities, rowCounts, readerContext)
            else -> throw AssertionError("Internal bug: Unexpected match mode: ${returning.matchMode}")
        }
        if (returning.kind != SaveReturningKind.INSERT) {
            markNotAcceptedRows(returning, entities, rowCounts)
        }
        val upsert = returning.upsert
        if (upsert != null && upsert.ignoreUpdate) {
            unloadAssociationsOfNotAcceptedRows(returning, entities, rowCounts)
        }
        return rowCounts
    }

    @Throws(SQLException::class)
    private fun readByOrder(
        returning: SaveReturning,
        rs: ResultSet,
        entities: EntityCollection<DraftSpi>,
        rowCounts: IntArray,
        readerContext: Reader.Context
    ) {
        val itr = entities.items().iterator()
        var index = 0
        while (rs.next()) {
            if (!itr.hasNext()) {
                throw unexpectedReturningRow(returning, null)
            }
            val values = readValues(returning, rs, readerContext)
            rowCounts[index++] = 1
            val item = itr.next()
            if (!isRejectedByLogicalDeleted(returning, values)) {
                apply(returning, item, values)
            }
        }
        if (itr.hasNext() && returning.kind == SaveReturningKind.INSERT) {
            throw ExecutionException(
                "The insert-returning statement for \"" +
                    returning.shape.type +
                    "\" returned fewer rows than inserted"
            )
        }
    }

    @Throws(SQLException::class)
    private fun readByKey(
        returning: SaveReturning,
        rs: ResultSet,
        entities: EntityCollection<DraftSpi>,
        rowCounts: IntArray,
        readerContext: Reader.Context
    ) {
        val itemMap = LinkedHashMap<List<Any?>, EntityCollection.Item<DraftSpi>>()
        val indexMap = LinkedHashMap<List<Any?>, Int>()
        var index = 0
        for (item in entities.items()) {
            val key = keyOf(item.getEntity(), returning.matchGetters)
            itemMap[key] = item
            indexMap[key] = index++
        }
        while (rs.next()) {
            val values = readValues(returning, rs, readerContext)
            val key = keyOf(returning, values)
            val item = itemMap[key] ?: throw unexpectedReturningRow(returning, key)
            rowCounts[indexMap[key]!!] = 1
            if (!isRejectedByLogicalDeleted(returning, values)) {
                apply(returning, item, values)
            }
        }
    }

    @Throws(SQLException::class)
    private fun readValues(
        returning: SaveReturning,
        rs: ResultSet,
        readerContext: Reader.Context
    ): Array<Any?> {
        val sqlClient = returning.ctx.options.sqlClient
        val values = arrayOfNulls<Any?>(returning.returningProps.size)
        readerContext.resetCol()
        for (i in returning.returningProps.indices) {
            values[i] = sqlClient.getReader(returning.returningProps[i])!!.read(rs, readerContext)
        }
        return values
    }

    private fun keyOf(draft: DraftSpi, getters: List<PropertyGetter>): List<Any?> {
        val key = ArrayList<Any?>(getters.size)
        for (getter in getters) {
            key.add(getter.get(draft))
        }
        return key
    }

    private fun keyOf(returning: SaveReturning, values: Array<Any?>): List<Any?> {
        val key = ArrayList<Any?>(returning.matchGetters.size)
        val sqlClient = returning.ctx.options.sqlClient
        for (i in returning.matchGetters.indices) {
            val getter = returning.matchGetters[i]
            val value = values[returning.matchIndexes[i]]
            key.add(Variables.process(value, getter.metadata().valueProp!!, sqlClient))
        }
        return key
    }

    private fun unexpectedReturningRow(returning: SaveReturning, key: Any?): ExecutionException {
        return ExecutionException(
            "The " +
                returning.kind.name.lowercase(Locale.ROOT) +
                "-returning statement returned unexpected row" +
                (if (key != null) " with key \"$key\"" else "") +
                " for \"" +
                returning.shape.type +
                "\""
        )
    }

    private fun isRejectedByLogicalDeleted(returning: SaveReturning, values: Array<Any?>): Boolean {
        val info = returning.logicalDeletedInfo
        if (info == null || returning.logicalDeletedIndex == -1) {
            return false
        }
        val deleted = info.isDeleted(values[returning.logicalDeletedIndex])
        return when (returning.logicalDeletedBehavior) {
            LogicalDeletedBehavior.REVERSED -> !deleted
            LogicalDeletedBehavior.DEFAULT -> deleted
            else -> false
        }
    }

    private fun apply(
        returning: SaveReturning,
        item: EntityCollection.Item<DraftSpi>,
        values: Array<Any?>
    ) {
        val entity = item.getEntity()
        apply(returning, entity, values)
        for (draft in item.getOriginalEntities()) {
            if (draft !== entity) {
                apply(returning, draft, values)
            }
        }
    }

    private fun apply(
        returning: SaveReturning,
        draft: DraftSpi,
        values: Array<Any?>
    ) {
        for (i in returning.returningProps.indices) {
            val prop: ImmutableProp = returning.returningProps[i]
            val propId: PropId = prop.id
            draft.__set(propId, values[i])
            draft.__show(propId, true)
        }
        returning.ctx.addSaveResultCoverage(draft, returning.returningProps)
    }

    private fun unloadAssociationsOfNotAcceptedRows(
        returning: SaveReturning,
        entities: EntityCollection<DraftSpi>,
        rowCounts: IntArray
    ) {
        val unloadedPropIds = ArrayList<PropId>()
        for (prop in returning.ctx.path.type.props.values) {
            if (!prop.isMiddleTableDefinition && prop.isAssociation(TargetLevel.PERSISTENT)) {
                unloadedPropIds.add(prop.id)
            }
        }
        if (unloadedPropIds.isEmpty()) {
            return
        }
        var index = 0
        for (item in entities.items()) {
            if (index < rowCounts.size && rowCounts[index++] != 0) {
                continue
            }
            for (propId in unloadedPropIds) {
                for (draft in item.getOriginalEntities()) {
                    draft.__unload(propId)
                }
            }
        }
    }

    private fun markNotAcceptedRows(
        returning: SaveReturning,
        entities: EntityCollection<DraftSpi>,
        rowCounts: IntArray
    ) {
        var index = 0
        for (item in entities.items()) {
            if (index < rowCounts.size && rowCounts[index++] != 0) {
                continue
            }
            returning.ctx.markSaveReturningNotAccepted(item.getEntity())
            for (draft in item.getOriginalEntities()) {
                returning.ctx.markSaveReturningNotAccepted(draft)
            }
        }
    }
}
