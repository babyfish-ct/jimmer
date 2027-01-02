package org.babyfish.jimmer.sql.transaction

import org.babyfish.jimmer.sql.runtime.ConnectionManager
import java.sql.Connection
import java.util.function.Function

/**
 * A connection manager with transaction management mechanism,
 * whether using an IOC framework or not.
 *
 * - If an IOC framework is used, its implementation should be an encapsulation of
 * the transaction management within the IOC framework. Taking `jimmer-spring-starter`
 * as an example, it is the `SpringConnectionManager` which will be created and
 * enabled automatically.
 *
 * - If no IOC framework is used, the class [AbstractTxConnectionManager] is the
 * lightweight implementation provided by jimmer, please specify the connection
 * manager of sqlClient by [ConnectionManager.simpleConnectionManager].
 */
interface TxConnectionManager : ConnectionManager {

    override fun <R> execute(block: Function<Connection, R>): R =
        executeTransaction(Propagation.SUPPORTS, block)

    fun <R> executeTransaction(block: Function<Connection, R>): R =
        executeTransaction(Propagation.REQUIRED, block)

    fun <R> executeTransaction(propagation: Propagation, block: Function<Connection, R>): R
}
