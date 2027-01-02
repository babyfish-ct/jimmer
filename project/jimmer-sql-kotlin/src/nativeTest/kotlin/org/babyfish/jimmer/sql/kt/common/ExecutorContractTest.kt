package org.babyfish.jimmer.sql.kt.common

import org.babyfish.jimmer.meta.ImmutableProp
import org.babyfish.jimmer.meta.ImmutablePropCategory
import org.babyfish.jimmer.meta.ImmutableType
import org.babyfish.jimmer.meta.PropId
import org.babyfish.jimmer.sql.db.DbConnection
import org.babyfish.jimmer.sql.runtime.ExecutionPurpose
import org.babyfish.jimmer.sql.runtime.Executor
import org.babyfish.jimmer.sql.runtime.ExecutorContext
import org.babyfish.jimmer.sql.runtime.SqlClientImplementor
import org.babyfish.jimmer.sql.runtime.SqlConnection
import org.babyfish.jimmer.sql.runtime.SqlException
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

private object FakeImmutableProp : ImmutableProp {
    override val id: PropId = PropId.byIndex(0)
    override val name: String = "fake"
    override val mappedBy: ImmutableProp? = null
    override val isMiddleTableDefinition: Boolean = false
    override val declaringType: ImmutableType get() = error("declaringType is not used")
    override val category: ImmutablePropCategory = ImmutablePropCategory.SCALAR
    override val targetType: ImmutableType get() = error("targetType is not used")
}
private object FakeExecutionPurpose : ExecutionPurpose {
    override val type: ExecutionPurpose.Type = ExecutionPurpose.Type.QUERY
}
private object FakeSqlClient : SqlClientImplementor
private object FakeJdbcConnection : SqlConnection by NativeTestDbConnection()

private class RecordingExecutor : Executor {
    var batchCalls: Int = 0
    var lastConstraintViolationTranslatable: Boolean? = null
    var cursorOpened: Boolean = false
    var cursorClosed: Boolean = false
    var closedCursorId: Long? = null

    override fun <R> execute(args: Executor.Args<R>): R {
        throw UnsupportedOperationException("Native executor stub")
    }

    override fun executeBatch(
        con: SqlConnection,
        sql: String,
        generatedIdProp: ImmutableProp?,
        purpose: ExecutionPurpose,
        sqlClient: SqlClientImplementor,
        constraintViolationTranslatable: Boolean
    ): Executor.BatchContext {
        batchCalls++
        lastConstraintViolationTranslatable = constraintViolationTranslatable
        return object : Executor.BatchContext {}
    }

    override fun openCursor(
        cursorId: Long,
        sql: String,
        variables: List<Any?>,
        variablePositions: List<Int>?,
        purpose: ExecutionPurpose,
        ctx: ExecutorContext?,
        sqlClient: SqlClientImplementor
    ) {
        cursorOpened = true
    }

    override fun closeCursor(cursorId: Long) {
        cursorClosed = true
        closedCursorId = cursorId
    }
}

class ExecutorContractTest {

    @Test
    fun testExecutorInterfaceIsAvailableOnNative() {
        val executor = RecordingExecutor()
        val context = executor.executeBatch(
            FakeJdbcConnection,
            "insert into t values (?)",
            FakeImmutableProp,
            FakeExecutionPurpose,
            FakeSqlClient
        )
        assertNotNull(context)
        assertEquals(1, executor.batchCalls)
        assertEquals(false, executor.lastConstraintViolationTranslatable)

        val context2 = executor.executeBatch(
            FakeJdbcConnection,
            "insert into t values (?)",
            null,
            FakeExecutionPurpose,
            FakeSqlClient,
            true
        )
        assertNotNull(context2)
        assertEquals(2, executor.batchCalls)
        assertEquals(true, executor.lastConstraintViolationTranslatable)

        executor.openCursor(
            7L,
            "select 1",
            emptyList(),
            null,
            FakeExecutionPurpose,
            null,
            FakeSqlClient
        )
        assertTrue(executor.cursorOpened)
        executor.closeCursor(7L)
        assertTrue(executor.cursorClosed)
        assertEquals(7L, executor.closedCursorId)
    }

    @Test
    fun testExecutorArgsAndPlatformExceptionAreAvailable() {
        val args = Executor.Args<Int>()
        assertNotNull(args)
        val error = assertFailsWith<SqlException> { throw SqlException() }
        assertTrue(error is Exception)
    }

    @Test
    fun testExecutorExecuteRemainsAbstract() {
        val executor = RecordingExecutor()
        assertFailsWith<UnsupportedOperationException> {
            executor.execute<Int>(Executor.Args())
        }
    }
}
