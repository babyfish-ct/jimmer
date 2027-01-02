package org.babyfish.jimmer.sql.transaction

import org.babyfish.jimmer.sql.exception.ExecutionException
import org.babyfish.jimmer.sql.runtime.ConnectionManager.ConnectionScope
import java.sql.Connection
import java.sql.SQLException
import java.util.function.Function

/**
 * Please don't use this class when using IOC framework such as spring,
 * quarkus, micronaut etc.
 *
 * When you are not using any IOC framework, this class can give a light
 * transaction propagation implementation.
 */
abstract class AbstractTxConnectionManager : TxConnectionManager {

    private val scopeLocal: ThreadLocal<Scope> = ThreadLocal()

    final override fun <R> execute(con: Connection?, block: Function<Connection, R>): R {
        if (con != null) {
            // No connection management, no transaction management, everything is controlled by user.
            return block.apply(con)
        }
        return executeTransaction(Propagation.SUPPORTS, block)
    }

    final override fun <R> execute(block: Function<Connection, R>): R {
        return executeTransaction(Propagation.SUPPORTS, block)
    }

    final override fun open(con: Connection?): ConnectionScope {
        if (con != null) {
            return ConnectionScope.userConnection(con)
        }
        try {
            val parent: Scope? = scopeLocal.get()
            val scope = createScope(parent, Propagation.SUPPORTS)
            scopeLocal.set(scope)
            return object : ConnectionScope {

                private var closed = false

                override fun connection(): Connection = scope.con

                override fun close() {
                    if (closed) {
                        return
                    }
                    closed = true
                    try {
                        scope.terminate(false)
                    } catch (ex: SQLException) {
                        throw ExecutionException("JDBC error raised: " + ex.message, ex)
                    } finally {
                        if (parent != null) {
                            scopeLocal.set(parent)
                        } else {
                            scopeLocal.remove()
                        }
                    }
                }
            }
        } catch (ex: SQLException) {
            throw ExecutionException("JDBC error raised: " + ex.message, ex)
        }
    }

    final override fun <R> executeTransaction(block: Function<Connection, R>): R {
        return executeTransaction(Propagation.REQUIRED, block)
    }

    final override fun <R> executeTransaction(propagation: Propagation, block: Function<Connection, R>): R {
        try {
            val parent: Scope? = scopeLocal.get()
            val scope = createScope(parent, propagation)
            scopeLocal.set(scope)
            try {
                val result: R
                try {
                    result = execute(scope.con, block)
                } catch (ex: RuntimeException) {
                    scope.terminate(true)
                    throw ex
                } catch (ex: Error) {
                    scope.terminate(true)
                    throw ex
                }
                scope.terminate(false)
                return result
            } finally {
                if (parent != null) {
                    scopeLocal.set(parent)
                } else {
                    scopeLocal.remove()
                }
            }
        } catch (ex: SQLException) {
            throw ExecutionException("JDBC error raised: " + ex.message, ex)
        }
    }

    @Throws(SQLException::class)
    protected abstract fun openConnection(): Connection

    @Throws(SQLException::class)
    protected open fun closeConnection(con: Connection) {
        con.close()
    }

    @Throws(SQLException::class)
    protected open fun startTransaction(con: Connection) {
        con.autoCommit = false
    }

    @Throws(SQLException::class)
    protected open fun commitTransaction(con: Connection) {
        con.commit()
    }

    @Throws(SQLException::class)
    protected open fun rollbackTransaction(con: Connection) {
        con.rollback()
    }

    @Throws(SQLException::class)
    protected open fun abortTransaction(con: Connection) {
        // The connection is borrowed from parent scope
        // However, the parent scope does not have transaction
        con.autoCommit = true
    }

    @Throws(SQLException::class)
    private fun createScope(parent: Scope?, propagation: Propagation): Scope =
        when (propagation) {
            Propagation.REQUIRES_NEW -> Scope(parent, false, true)
            Propagation.SUPPORTS -> Scope(parent, true, parent != null && parent.withTransaction)
            Propagation.NOT_SUPPORTED -> Scope(parent, true, false)
            Propagation.MANDATORY -> {
                if (parent == null || !parent.withTransaction) {
                    throw ExecutionException(
                        "The transaction propagation is \"MANDATORY\" but there is no transaction context"
                    )
                }
                Scope(parent, true, true)
            }
            Propagation.NEVER -> {
                if (parent != null && parent.withTransaction) {
                    throw ExecutionException(
                        "The transaction propagation is \"NEVER\" but there is already a transaction context"
                    )
                }
                Scope(parent, true, false)
            }
            Propagation.REQUIRED -> Scope(parent, true, true)
        }

    private inner class Scope(
        parent: Scope?,
        borrow: Boolean,
        val withTransaction: Boolean
    ) {

        val con: Connection

        private val connectionOwner: Boolean

        private val transactionOwner: Boolean

        init {
            var borrowFlag = borrow
            if (parent != null && parent.withTransaction && !withTransaction) {
                borrowFlag = false
            }
            val connection: Connection
            if (parent != null && borrowFlag) {
                connection = parent.con
                connectionOwner = false
            } else {
                connection = openConnection()
                connectionOwner = true
            }
            con = connection
            transactionOwner = when {
                !withTransaction -> false
                connectionOwner -> true
                else -> !(parent?.withTransaction ?: false)
            }
            if (transactionOwner) {
                try {
                    startTransaction(connection)
                } catch (ex: SQLException) {
                    closeConnection(connection)
                    throw ex
                } catch (ex: RuntimeException) {
                    closeConnection(connection)
                    throw ex
                } catch (ex: Error) {
                    closeConnection(connection)
                    throw ex
                }
            }
        }

        @Throws(SQLException::class)
        fun terminate(error: Boolean) {
            val con = this.con
            try {
                if (transactionOwner) {
                    if (error) {
                        rollbackTransaction(con)
                    } else {
                        commitTransaction(con)
                    }
                    if (!connectionOwner) {
                        abortTransaction(con)
                    }
                }
            } finally {
                if (connectionOwner) {
                    closeConnection(con)
                }
            }
        }
    }
}
