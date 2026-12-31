package org.babyfish.jimmer.sql.runtime

import kotlin.jvm.JvmField
import kotlin.jvm.JvmStatic
import org.babyfish.jimmer.sql.db.DbCloseable
import org.babyfish.jimmer.sql.db.DbConnection
import org.babyfish.jimmer.sql.db.DbConnectionProvider

/**
 * Native connection scope manager over the database-neutral connection SPI.
 */
interface ConnectionManager {

    fun <R> execute(con: DbConnection?, block: (DbConnection) -> R): R

    fun <R> execute(block: (DbConnection) -> R): R = execute(null, block)

    fun open(con: DbConnection?): ConnectionScope {
        if (con != null) {
            return ConnectionScope.userConnection(con)
        }
        val current = org.babyfish.jimmer.sql.db.DbConnectionContext.currentConnection()
        if (current != null) {
            return ConnectionScope.userConnection(current)
        }
        throw UnsupportedOperationException(
            "The current connection manager does not support streaming without an explicit or context connection; " +
                "use ConnectionManager.simpleConnectionManager(provider)"
        )
    }

    interface ConnectionScope : DbCloseable {
        fun connection(): DbConnection

        override fun close()

        companion object {
            @JvmStatic
            fun userConnection(con: DbConnection): ConnectionScope = object : ConnectionScope {
                override fun connection(): DbConnection = con
                override fun close() {}
            }
        }
    }

    companion object {

        @JvmField
        val EXTERNAL_ONLY: ConnectionManager = object : ConnectionManager {
            override fun <R> execute(con: DbConnection?, block: (DbConnection) -> R): R {
                val connection = con ?: throw IllegalArgumentException(
                    "The connection manager is not specified, so EXTERNAL_ONLY requires an explicit connection"
                )
                return block(connection)
            }
        }

        @JvmStatic
        fun singleConnectionManager(connection: DbConnection?): ConnectionManager {
            val singleConnection = connection ?: return EXTERNAL_ONLY
            return object : ConnectionManager {
                override fun <R> execute(con: DbConnection?, block: (DbConnection) -> R): R =
                    block(con ?: singleConnection)
            }
        }

        @JvmStatic
        fun defaultConnectionManager(provider: DbConnectionProvider?): ConnectionManager =
            if (provider == null) EXTERNAL_ONLY else simpleConnectionManager(provider)

        @JvmStatic
        fun simpleConnectionManager(provider: DbConnectionProvider): ConnectionManager =
            object : ConnectionManager {
                override fun <R> execute(con: DbConnection?, block: (DbConnection) -> R): R {
                    if (con != null) {
                        return block(con)
                    }
                    val connection = provider.openConnection()
                    try {
                        return block(connection)
                    } finally {
                        connection.close()
                    }
                }

                override fun open(con: DbConnection?): ConnectionScope {
                    val connection = con ?: provider.openConnection()
                    return object : ConnectionScope {
                        override fun connection(): DbConnection = connection
                        override fun close() {
                            if (con == null) {
                                connection.close()
                            }
                        }
                    }
                }
            }
    }
}
