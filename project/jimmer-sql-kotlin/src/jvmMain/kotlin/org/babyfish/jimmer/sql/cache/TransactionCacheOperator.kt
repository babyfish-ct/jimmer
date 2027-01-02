package org.babyfish.jimmer.sql.cache

import org.babyfish.jimmer.json.JsonCodec
import org.babyfish.jimmer.json.JsonWriter
import org.babyfish.jimmer.meta.ImmutableProp
import org.babyfish.jimmer.meta.ImmutableType
import org.babyfish.jimmer.sql.cache.spi.AbstractCacheOperator
import org.babyfish.jimmer.sql.dialect.Dialect
import org.babyfish.jimmer.sql.dialect.PaginationContext
import org.babyfish.jimmer.sql.exception.ExecutionException
import org.babyfish.jimmer.sql.runtime.ConnectionManager
import org.babyfish.jimmer.sql.runtime.JSqlClientImplementor
import org.slf4j.LoggerFactory
import java.sql.Connection
import java.sql.SQLException
import java.util.Collections
import java.util.LinkedHashMap
import java.util.LinkedHashSet
import java.util.Objects
import java.util.function.Function

private const val ID = "ID"
private const val IMMUTABLE_TYPE = "IMMUTABLE_TYPE"
private const val IMMUTABLE_PROP = "IMMUTABLE_PROP"
private const val CACHE_KEY = "CACHE_KEY"
private const val REASON = "REASON"

open class TransactionCacheOperator : AbstractCacheOperator {

    private var _sql: Sql? = null

    private var jsonCodec: JsonCodec? = null

    private val batchSize: Int

    constructor() : this(null, 32)

    constructor(batchSize: Int) : this(null, batchSize)

    constructor(jsonCodec: JsonCodec?) : this(jsonCodec, 32)

    constructor(jsonCodec: JsonCodec?, batchSize: Int) {
        if (batchSize < 1) {
            throw IllegalArgumentException("`batchSize` cannot be less than 1")
        }
        this.jsonCodec = jsonCodec
        this.batchSize = batchSize
    }

    protected override fun onInitialize(sqlClient: JSqlClientImplementor) {
        if (jsonCodec == null) {
            jsonCodec = sqlClient.jsonCodec
        }
        val schema: String? = sqlClient.metadataStrategy.schemaStrategy.systemTableSchema()
        val qualifiedTableName = if (schema == null || schema.isEmpty()) {
            TABLE_NAME
        } else {
            schema + "." + TABLE_NAME
        }
        _sql = Sql(qualifiedTableName, sqlClient.dialect)

        val connectionManager: ConnectionManager? = sqlClient.connectionManager
        if (connectionManager == null) {
            throw IllegalArgumentException("The `sqlClient` must support connection manager")
        }
        connectionManager.execute(Function<Connection, Any?> { con ->
            try {
                val exists = con.metaData.getTables(
                    con.catalog,
                    if (schema == null || schema.isEmpty()) con.schema else schema,
                    TABLE_NAME,
                    null
                ).use { it.next() } || con.metaData.getTables(
                    null,
                    if (schema == null || schema.isEmpty()) null else schema.lowercase(),
                    TABLE_NAME.lowercase(),
                    null
                ).use { it.next() }
                if (!exists) {
                    con.createStatement().use { statement ->
                        val ddl = sqlClient.dialect.transCacheOperatorTableDDL()
                            .replace(TABLE_NAME, qualifiedTableName)
                        statement.execute(ddl)
                    }
                }
                null
            } catch (ex: SQLException) {
                throw ExecutionException(
                    "Cannot create table `" + qualifiedTableName + "`",
                    ex
                )
            }
        })
    }

    private fun sql(): Sql =
        _sql ?: throw IllegalStateException("The current cache operator has not been initialized")

    override fun delete(cache: UsedCache<Any, *>, key: Any?, reason: Any?) {
        if (reason != null && reason !is String) {
            throw IllegalArgumentException(
                "The cache deletion reason can only be null or string when trigger type is `TRANSACTION_ONLY`"
            )
        }
        save(cache.type(), cache.prop(), Collections.singleton(key), reason as String?)
    }

    override fun deleteAll(
        cache: UsedCache<Any, *>,
        keys: Collection<@JvmSuppressWildcards Any?>,
        reason: Any?
    ) {
        if (keys.isEmpty()) {
            return
        }
        if (reason != null && reason !is String) {
            throw IllegalArgumentException(
                "The cache deletion reason can only be null or string when trigger type is `TRANSACTION_ONLY`"
            )
        }
        save(cache.type(), cache.prop(), keys, reason as String?)
    }

    private fun save(
        type: ImmutableType?,
        prop: ImmutableProp?,
        keys: Collection<Any?>,
        reason: String?
    ) {
        sqlClient().connectionManager.execute(Function<Connection, Any?> { con ->
            try {
                con.prepareStatement(sql().insert).use { stmt ->
                    val keyWriter: JsonWriter<Any?> =
                        jsonCodec!!.writerFor<Any?>(keyType(type, prop))
                    for (key in keys) {
                        stmt.setString(1, type?.toString())
                        stmt.setString(2, prop?.toString())
                        stmt.setString(3, keyWriter.writeAsString(key))
                        stmt.setString(4, reason)
                        stmt.addBatch()
                    }
                    stmt.executeBatch()
                }
            } catch (ex: Exception) {
                throw ExecutionException("Failed to save delayed cache deletion", ex)
            }
            null
        })
    }

    open fun flush() {
        for (i in 0 until 10) {
            if (sqlClient().connectionManager.execute(
                    Function<Connection, Int> { con -> flush(con) }
                ) < batchSize
            ) {
                break
            }
        }
    }

    private fun flush(con: Connection): Int {
        val ids = selectOperationIds(con)
        if (ids.isEmpty()) {
            return 0
        }
        val keyMap = getAndLockOperationKeyMap(ids, con)
        CacheOperator.suspending(Runnable { executeOperations(keyMap) })
        deleteOperations(ids, con)
        return ids.size
    }

    private fun selectOperationIds(con: Connection): List<Long> {
        val idSql = sql().getSelectIdSql(batchSize)
        val ids = ArrayList<Long>()
        try {
            con.prepareStatement(idSql).use { stmt ->
                stmt.executeQuery().use { rs ->
                    while (rs.next()) {
                        ids.add(rs.getLong(1))
                    }
                }
            }
        } catch (ex: SQLException) {
            LOGGER.warn("Failed to flush transaction cache operator", ex)
        }
        return ids
    }

    private fun getAndLockOperationKeyMap(
        ids: Collection<Long>,
        con: Connection
    ): Map<MergedKey, Set<Any?>> {
        val builder = StringBuilder()
        builder.append(sql().selectPrefix).append('(')
        for (i in ids.size downTo 1) {
            builder.append('?')
            if (i > 1) {
                builder.append(", ")
            }
        }
        builder.append(") for update")
        val keyMap = LinkedHashMap<MergedKey, MutableSet<Any?>>()
        try {
            con.prepareStatement(builder.toString()).use { stmt ->
                var index = 0
                for (id in ids) {
                    stmt.setLong(++index, id)
                }
                stmt.executeQuery().use { rs ->
                    while (rs.next()) {
                        val type = typeFromString(rs.getString(2))
                        val prop = propFromString(rs.getString(3))
                        val json = rs.getString(4)
                        val key: Any? = jsonCodec!!
                            .readerFor<Any?>(keyType(type, prop))
                            .read(json)
                        val reason = rs.getString(5)
                        keyMap
                            .computeIfAbsent(MergedKey(type, prop, reason)) { LinkedHashSet() }
                            .add(key)
                    }
                }
            }
        } catch (ex: Exception) {
            throw ExecutionException("Failed to read delayed cache deletion", ex)
        }
        return keyMap
    }

    private fun keyType(type: ImmutableType?, prop: ImmutableProp?): Class<*> =
        (type ?: prop!!.declaringType).idProp.elementClass

    private fun executeOperations(keyMap: Map<MergedKey, Set<Any?>>) {
        for ((mergedKey, keys) in keyMap) {
            val prop = mergedKey.prop
            val cache: Cache<Any?, Any?>? = if (prop == null) {
                sqlClient().caches.getObjectCache<Any?, Any?>(mergedKey.type!!)
            } else {
                sqlClient().caches.getPropertyCache<Any?, Any?>(prop)
            }
            val reason = mergedKey.reason
            if (keys.size == 1) {
                cache!!.delete(keys.iterator().next(), reason)
            } else {
                cache!!.deleteAll(keys, reason)
            }
        }
    }

    private fun deleteOperations(ids: Collection<Long>, con: Connection) {
        val builder = StringBuilder()
        builder.append(sql().deletePrefix).append('(')
        for (i in ids.size downTo 1) {
            builder.append('?')
            if (i > 1) {
                builder.append(", ")
            }
        }
        builder.append(')')
        try {
            con.prepareStatement(builder.toString()).use { stmt ->
                var index = 0
                for (id in ids) {
                    stmt.setLong(++index, id)
                }
                stmt.executeUpdate()
            }
        } catch (ex: Exception) {
            LOGGER.warn("Failed to delete transaction cache operations", ex)
        }
    }

    private fun typeFromString(typeName: String?): ImmutableType? {
        if (typeName == null) {
            return null
        }
        val javaClass = Class.forName(
            typeName,
            true,
            Thread.currentThread().contextClassLoader
        )
        return ImmutableType.get(javaClass)
    }

    private fun propFromString(propPath: String?): ImmutableProp? {
        if (propPath == null) {
            return null
        }
        val lastDotIndex = propPath.lastIndexOf('.')
        if (lastDotIndex == -1) {
            throw IllegalArgumentException(
                "Illegal property path \"" +
                    propPath +
                    "\""
            )
        }
        return typeFromString(propPath.substring(0, lastDotIndex))!!
            .getProp(propPath.substring(lastDotIndex + 1))
    }

    private class Sql(qualifiedTableName: String, val dialect: Dialect) {

        val insert: String

        val selectIdBase: String

        val selectPrefix: String

        val deletePrefix: String

        init {
            insert = "insert into " +
                qualifiedTableName + "(" +
                IMMUTABLE_TYPE +
                ", " +
                IMMUTABLE_PROP +
                ", " +
                CACHE_KEY +
                ", " +
                REASON +
                ") values(?, ?, ?, ?)"

            selectIdBase = "select " +
                ID +
                " from " +
                qualifiedTableName +
                " order by " +
                ID

            selectPrefix = "select " +
                ID +
                ", " +
                IMMUTABLE_TYPE +
                ", " +
                IMMUTABLE_PROP +
                ", " +
                CACHE_KEY +
                ", " +
                REASON +
                " from " +
                qualifiedTableName +
                " where " +
                ID +
                " in"

            deletePrefix = "delete from " +
                qualifiedTableName +
                " where " +
                ID +
                " in"
        }

        fun getSelectIdSql(limit: Int): String {
            val builder = StringBuilder()
            val ctx = SimplePaginationContext(builder, selectIdBase, limit, 0)
            dialect.paginate(ctx)
            return builder.toString()
        }
    }

    private class SimplePaginationContext(
        private val builder: StringBuilder,
        private val baseSql: String,
        private val limit: Int,
        private val offset: Long
    ) : PaginationContext {

        private var isOrigin = true

        override fun getLimit(): Int = limit

        override fun getOffset(): Long = offset

        override fun isIdOnly(): Boolean = true

        override fun origin(): PaginationContext {
            if (isOrigin) {
                builder.append(baseSql)
            }
            return this
        }

        override fun space(): PaginationContext {
            builder.append(' ')
            return this
        }

        override fun newLine(): PaginationContext {
            builder.append('\n')
            return this
        }

        override fun sql(sql: String): PaginationContext {
            builder.append(sql)
            return this
        }

        override fun variable(value: Any): PaginationContext {
            builder.append(value)
            return this
        }
    }

    private class MergedKey(
        val type: ImmutableType?,
        val prop: ImmutableProp?,
        val reason: String?
    ) {

        override fun equals(other: Any?): Boolean {
            if (this === other) return true
            if (other == null || javaClass != other.javaClass) return false
            other as MergedKey
            return type == other.type && prop == other.prop && reason == other.reason
        }

        override fun hashCode(): Int =
            Objects.hash(type, prop, reason)

        override fun toString(): String =
            "MergedKey{type=$type, prop=$prop, reason=$reason}"
    }

    companion object {

        const val TABLE_NAME: String = "JIMMER_TRANS_CACHE_OPERATOR"

        private val LOGGER = LoggerFactory.getLogger(TransactionCacheOperator::class.java)
    }
}
