package org.babyfish.jimmer.sql.runtime

import org.babyfish.jimmer.sql.transaction.AbstractTxConnectionManager
import org.babyfish.jimmer.sql.transaction.TxConnectionManager
import java.sql.Connection
import java.sql.SQLException
import java.util.function.Function
import javax.sql.DataSource

interface ConnectionManager {

    fun <R> execute(con: Connection?, block: Function<Connection, R>): R

    fun <R> execute(block: Function<Connection, R>): R = execute(null, block)

    fun open(con: Connection?): ConnectionScope {
        if (con != null) {
            return ConnectionScope.userConnection(con)
        }
        throw UnsupportedOperationException(
            "The current connection manager does not support streaming without explicit JDBC connection"
        )
    }

    interface ConnectionScope : AutoCloseable {

        fun connection(): Connection

        override fun close()

        companion object {

            @JvmStatic
            fun userConnection(con: Connection): ConnectionScope =
                object : ConnectionScope {
                    override fun connection(): Connection = con

                    override fun close() {
                    }
                }
        }
    }

    companion object {

        @JvmField
        val EXTERNAL_ONLY: ConnectionManager =
            object : ConnectionManager {
                override fun <R> execute(con: Connection?, block: Function<Connection, R>): R {
                    val connection = con ?: throw IllegalArgumentException(
                        "The connection manager is not specified " +
                            "so \"ConnectionManager.EXTERNAL_ONLY\" " +
                            "which does not support no explicit JDBC " +
                            "connection execution is used as default. " +
                            "There are 2 choices: " +
                            "1. Specify the connection when execute statement/command" +
                            "2. Specify the connection manager"
                    )
                    return block.apply(connection)
                }
            }

        @JvmStatic
        fun singleConnectionManager(connection: Connection?): ConnectionManager {
            val singleConnection = connection ?: return EXTERNAL_ONLY
            return object : ConnectionManager {
                override fun <R> execute(con: Connection?, block: Function<Connection, R>): R =
                    block.apply(con ?: singleConnection)
            }
        }

        @JvmStatic
        fun simpleConnectionManager(dataSource: DataSource): TxConnectionManager =
            object : AbstractTxConnectionManager() {
                override fun openConnection(): Connection = dataSource.connection
            }
    }
}
