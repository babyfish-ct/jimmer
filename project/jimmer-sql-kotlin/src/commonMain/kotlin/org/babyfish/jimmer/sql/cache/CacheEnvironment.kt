package org.babyfish.jimmer.sql.cache

import org.babyfish.jimmer.sql.SqlClient
import org.babyfish.jimmer.sql.compat.PlatformObjects
import org.babyfish.jimmer.sql.runtime.SqlConnection

open class CacheEnvironment<K, V>(
    sqlClient: SqlClient?,
    connection: SqlConnection?,
    loader: CacheLoader<K, V>?,
    requiresNewDraftContext: Boolean
) {

    private val _sqlClient: SqlClient =
        PlatformObjects.requireNonNull(sqlClient, "sqlClient cannot be null")

    private val _connection: SqlConnection =
        PlatformObjects.requireNonNull(connection, "connection cannot be null")

    private val _loader: CacheLoader<K, V> = PlatformObjects.requireNonNull(
        CacheLoaderWrapper.wrap(
            PlatformObjects.requireNonNull(loader, "loader cannot be null"),
            requiresNewDraftContext
        ),
        "loader cannot be null"
    )

    open val sqlClient: SqlClient
        get() = _sqlClient

    open val connection: SqlConnection
        get() = _connection

    open val loader: CacheLoader<K, V>
        get() = _loader

    override fun hashCode(): Int =
        PlatformObjects.hash(_sqlClient, _connection, _loader)

    override fun equals(other: Any?): Boolean {
        if (this === other) return true
        if (other == null || other::class != this::class) return false
        other as CacheEnvironment<*, *>
        return _sqlClient == other._sqlClient &&
            _connection == other._connection &&
            _loader == other._loader
    }

    override fun toString(): String =
        "CacheEnvironment{sqlClient=$_sqlClient, connection=$_connection, loader=$_loader}"
}
