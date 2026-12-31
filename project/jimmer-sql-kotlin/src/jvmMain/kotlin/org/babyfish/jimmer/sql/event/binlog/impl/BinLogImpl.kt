package org.babyfish.jimmer.sql.event.binlog.impl

import org.babyfish.jimmer.json.Node
import org.babyfish.jimmer.meta.ImmutableType
import org.babyfish.jimmer.sql.association.meta.AssociationType
import org.babyfish.jimmer.sql.cache.TransactionCacheOperator
import org.babyfish.jimmer.sql.event.Triggers
import org.babyfish.jimmer.sql.event.binlog.BinLog
import org.babyfish.jimmer.sql.meta.MetadataStrategy
import org.babyfish.jimmer.sql.meta.impl.DatabaseIdentifiers
import org.babyfish.jimmer.sql.runtime.EntityManager
import org.slf4j.LoggerFactory
import java.util.HashSet

open class BinLogImpl(
    private val entityManager: EntityManager,
    private val microServiceName: String?,
    private val strategy: MetadataStrategy,
    parser: BinLogParser,
    private val triggers: Triggers
) : BinLog {

    private val parserField: BinLogParser = parser

    override fun accept(tableName: String, oldData: Node?, newData: Node?) {
        accept(tableName, oldData, newData, null)
    }

    override fun accept(tableName: String, oldData: Node?, newData: Node?, reason: String?) {
        val isOldNull = oldData == null || oldData.isNull()
        val isNewNull = newData == null || newData.isNull()
        if (isOldNull && isNewNull) {
            return
        }
        val typeMap = entityManager.getTypeMapByServiceAndTable(microServiceName, tableName, strategy)
        if (typeMap.isEmpty()) {
            if (!EXCLUDED_TABLE_NAMES.contains(DatabaseIdentifiers.comparableIdentifier(tableName))) {
                LOGGER.warn(
                    "Illegal table name \"{}\" of micro service \"{}\", it is not managed by current entity manager",
                    tableName,
                    microServiceName
                )
            }
            return
        }
        for (type in typeMap.values) {
            if (type is AssociationType) {
                val associationType = type
                val filterInfo = associationType.joinTableFilterInfo
                val oldRow: MiddleRow<Any?, Any?>? = if (isOldNull) {
                    null
                } else {
                    parserField.parseMiddleRow(associationType.baseProp, oldData)
                }
                val newRow: MiddleRow<Any?, Any?>? = if (isNewNull) {
                    null
                } else {
                    MiddleRow.merge(oldRow, parserField.parseMiddleRow(associationType.baseProp, newData))
                }
                if (oldRow != null && !(oldRow.deleted == true) &&
                    (filterInfo == null ||
                        oldRow.filteredValue == null ||
                        filterInfo.values.contains(oldRow.filteredValue))
                ) {
                    triggers.fireMiddleTableDelete(
                        associationType.baseProp,
                        oldRow.sourceId,
                        oldRow.targetId,
                        null,
                        reason
                    )
                }
                if (newRow != null && !(newRow.deleted == true) &&
                    (filterInfo == null ||
                        newRow.filteredValue == null ||
                        filterInfo.values.contains(newRow.filteredValue))
                ) {
                    triggers.fireMiddleTableInsert(
                        associationType.baseProp,
                        newRow.sourceId,
                        newRow.targetId,
                        null,
                        reason
                    )
                }
            } else {
                triggers.fireEntityTableChange(
                    parserField.parseEntity(type, oldData),
                    parserField.parseEntity(type, newData),
                    null,
                    reason
                )
            }
        }
    }

    open fun parser(): BinLogParser =
        parserField

    companion object {

        private val LOGGER = LoggerFactory.getLogger(BinLog::class.java)

        private val EXCLUDED_TABLE_NAMES: Set<String> = standardTableNames(
            TransactionCacheOperator.TABLE_NAME
        )

        private fun standardTableNames(vararg tableNames: String): Set<String> {
            val set = HashSet<String>()
            for (tableName in tableNames) {
                set.add(DatabaseIdentifiers.comparableIdentifier(tableName))
            }
            return set
        }
    }
}
