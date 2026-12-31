package org.babyfish.jimmer.sql.cache

import org.babyfish.jimmer.sql.JSqlClient
import java.sql.Connection
import java.util.Objects

open class CacheEnvironment<K, V>(
    sqlClient: JSqlClient?,
    connection: Connection?,
    loader: CacheLoader<K, V>?,
    requiresNewDraftContext: Boolean
) {

    private val _sqlClient: JSqlClient =
        Objects.requireNonNull(sqlClient, "sqlClient cannot be null")!!

    private val _connection: Connection =
        Objects.requireNonNull(connection, "connection cannot be null")!!

    private val _loader: CacheLoader<K, V> = CacheLoaderWrapper.wrap(
        Objects.requireNonNull(loader, "loader cannot be null")!!,
        requiresNewDraftContext
    )!!

    open val sqlClient: JSqlClient
        get() = _sqlClient

    open val connection: Connection
        get() = _connection

    open val loader: CacheLoader<K, V>
        get() = _loader

    override fun hashCode(): Int =
        Objects.hash(_sqlClient, _connection, _loader)

    override fun equals(other: Any?): Boolean {
        if (this === other) return true
        if (other == null || javaClass != other.javaClass) return false
        other as CacheEnvironment<*, *>
        return _sqlClient == other._sqlClient &&
            _connection == other._connection &&
            _loader == other._loader
    }

    override fun toString(): String =
        "CacheEnvironment{sqlClient=$_sqlClient, connection=$_connection, loader=$_loader}"
}
