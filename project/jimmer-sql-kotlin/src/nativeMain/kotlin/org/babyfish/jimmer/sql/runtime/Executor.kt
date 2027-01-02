package org.babyfish.jimmer.sql.runtime

import org.babyfish.jimmer.meta.ImmutableProp
import org.babyfish.jimmer.sql.db.DbConnection
import org.babyfish.jimmer.sql.db.DbPreparedStatement

actual interface Executor {
    actual fun <R> execute(args: Args<R>): R

    actual fun executeBatch(
        con: SqlConnection,
        sql: String,
        generatedIdProp: ImmutableProp?,
        purpose: ExecutionPurpose,
        sqlClient: SqlClientImplementor
    ): BatchContext = executeBatch(
        con, sql, generatedIdProp, purpose, sqlClient, false
    )

    actual fun executeBatch(
        con: SqlConnection,
        sql: String,
        generatedIdProp: ImmutableProp?,
        purpose: ExecutionPurpose,
        sqlClient: SqlClientImplementor,
        constraintViolationTranslatable: Boolean
    ): BatchContext

    actual fun openCursor(
        cursorId: Long,
        sql: String,
        variables: List<Any?>,
        variablePositions: List<Int>?,
        purpose: ExecutionPurpose,
        ctx: ExecutorContext?,
        sqlClient: SqlClientImplementor
    ) {
    }

    actual fun closeCursor(cursorId: Long) {
    }

    actual class Args<R>(
        val sqlClient: SqlClientImplementor?,
        val con: DbConnection?,
        val sql: String,
        val variables: List<Any?>,
        val variablePositions: List<Int>?,
        val purpose: ExecutionPurpose,
        val statementFactory: StatementFactory?,
        val block: ((DbPreparedStatement, Args<R>) -> R)?,
        val ctx: ExecutorContext? = null,
        val closingCursorId: Long? = null
    ) {
        constructor() : this(
            null,
            null,
            "",
            emptyList(),
            null,
            ExecutionPurpose.QUERY,
            null,
            null
        )
    }

    actual interface BatchContext {
        fun add(variables: List<Any?>): Int = 0
        fun execute(): List<Int> = emptyList()
        fun close() {}
    }
}
