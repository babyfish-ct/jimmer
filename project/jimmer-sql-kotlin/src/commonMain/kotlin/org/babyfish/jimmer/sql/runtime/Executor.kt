package org.babyfish.jimmer.sql.runtime

import org.babyfish.jimmer.meta.ImmutableProp

/**
 * Platform-neutral SQL execution contract.
 *
 * The JVM implementation keeps the completeness of the JDBC-backed executor;
 * native targets currently expose the contract only.
 */
expect interface Executor {

    fun <R> execute(args: Args<R>): R

    open fun executeBatch(
        con: SqlConnection,
        sql: String,
        generatedIdProp: ImmutableProp?,
        purpose: ExecutionPurpose,
        sqlClient: SqlClientImplementor
    ): BatchContext

    fun executeBatch(
        con: SqlConnection,
        sql: String,
        generatedIdProp: ImmutableProp?,
        purpose: ExecutionPurpose,
        sqlClient: SqlClientImplementor,
        constraintViolationTranslatable: Boolean
    ): BatchContext

    open fun openCursor(
        cursorId: Long,
        sql: String,
        variables: List<Any?>,
        variablePositions: List<Int>?,
        purpose: ExecutionPurpose,
        ctx: ExecutorContext?,
        sqlClient: SqlClientImplementor
    )

    open fun closeCursor(cursorId: Long)

    class Args<R>

    interface BatchContext
}
