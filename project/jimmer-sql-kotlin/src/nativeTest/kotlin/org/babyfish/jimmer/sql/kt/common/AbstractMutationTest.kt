package org.babyfish.jimmer.sql.kt.common

import org.babyfish.jimmer.sql.ast.mutation.MutationResultItem
import org.babyfish.jimmer.sql.ast.mutation.QueryReason
import org.babyfish.jimmer.sql.kt.ast.KExecutable
import org.babyfish.jimmer.sql.kt.ast.mutation.KBatchSaveResult
import org.babyfish.jimmer.sql.kt.ast.mutation.KMutationResult
import org.babyfish.jimmer.sql.kt.ast.mutation.KSimpleSaveResult
import org.babyfish.jimmer.sql.runtime.SqlConnection
import kotlin.reflect.KClass
import kotlin.reflect.KProperty1
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertSame
import kotlin.test.expect
import kotlin.test.fail

abstract class AbstractMutationTest : AbstractTest() {

    protected fun executeAndExpectRowCount(
        executable: KExecutable<Int>,
        block: ExpectDSLWithRowCount.() -> Unit
    ) {
        executeAndExpectRowCount({ executable.execute(it) }, block)
    }

    protected fun executeAndExpectRowCount(
        rowCountBlock: (SqlConnection) -> Int,
        block: ExpectDSLWithRowCount.() -> Unit
    ) {
        clearExecutions()
        resetDatabase()
        val dbConnection = databaseProvider.openConnection()
        try {
            var affectedRowCount = 0
            var throwable: Throwable? = null
            try {
                affectedRowCount = rowCountBlock(dbConnection)
            } catch (ex: Throwable) {
                throwable = ex
            }
            assertRowCount(throwable, affectedRowCount, block)
        } finally {
            dbConnection.close()
        }
    }

    protected fun executeAndExpectResult(
        executeBlock: (SqlConnection) -> KMutationResult,
        block: ExpectDSLWithResult.() -> Unit
    ) {
        clearExecutions()
        resetDatabase()
        val dbConnection = databaseProvider.openConnection()
        try {
            var result: KMutationResult? = null
            var throwable: Throwable? = null
            try {
                result = executeBlock(dbConnection)
            } catch (ex: Throwable) {
                throwable = ex
            }
            assertResult(throwable, result, block)
        } finally {
            dbConnection.close()
        }
    }

    protected fun <T> connectAndExpect(
        action: (SqlConnection) -> T,
        block: ExpectDSLWithValue<T>.() -> Unit
    ) {
        clearExecutions()
        resetDatabase()
        val dbConnection = databaseProvider.openConnection()
        try {
            var value: T? = null
            var throwable: Throwable? = null
            try {
                value = action(dbConnection)
            } catch (ex: Throwable) {
                throwable = ex
            }
            val dsl = ExpectDSLWithValue(executions, throwable, value)
            block(dsl)
            dsl.close()
        } finally {
            dbConnection.close()
        }
    }

    private fun assertRowCount(
        throwable: Throwable?,
        rowCount: Int,
        block: ExpectDSLWithRowCount.() -> Unit
    ) {
        val dsl = ExpectDSLWithRowCount(executions, throwable, rowCount)
        block(dsl)
        dsl.close()
    }

    private fun assertResult(
        throwable: Throwable?,
        result: KMutationResult?,
        block: ExpectDSLWithResult.() -> Unit
    ) {
        val dsl = ExpectDSLWithResult(executions, throwable, result)
        block(dsl)
        dsl.close()
    }

    protected open class ExpectDSL(
        protected val executions: List<Execution>,
        protected var throwable: Throwable?
    ) {
        private var statementCount = 0
        private var throwableChecked = false

        fun statement(block: StatementDSL.() -> Unit) {
            val index = statementCount++
            if (index < executions.size) {
                block(StatementDSL(index, executions[index]))
            } else if (throwable != null) {
                throw throwable!!
            } else {
                fail("Two many statements, max statement count: ${executions.size}")
            }
        }

        fun throwable(block: ThrowableDSL.() -> Unit) {
            assertNotNull(throwable, "No throwable.")
            block(ThrowableDSL(throwable))
            throwableChecked = true
        }

        open fun close() {
            assertEquals(
                statementCount,
                executions.size,
                "Error statement count."
            )
            if (throwable != null && !throwableChecked) {
                throw throwable!!
            }
        }
    }

    protected class ExpectDSLWithRowCount(
        executions: List<Execution>,
        throwable: Throwable?,
        private val rowCount: Int
    ) : ExpectDSL(executions, throwable) {
        fun rowCount(rowCount: Int) {
            if (throwable == null) {
                assertEquals(rowCount, this.rowCount, "bad row count")
            }
        }
    }

    protected class ExpectDSLWithResult(
        executions: List<Execution>,
        throwable: Throwable?,
        private val result: KMutationResult?
    ) : ExpectDSL(executions, throwable) {
        private var entityCount = 0

        fun totalRowCount(totalRowCount: Int): ExpectDSLWithResult {
            assertNotNull(result)
            assertEquals(totalRowCount, result!!.totalAffectedRowCount)
            return this
        }

        fun rowCount(entityType: KClass<*>, rowCount: Int): ExpectDSLWithResult {
            assertNotNull(result)
            assertEquals(
                rowCount,
                result!!.affectedRowCount(entityType),
                "rowCountMap['$entityType']"
            )
            return this
        }

        fun rowCount(prop: KProperty1<*, *>, rowCount: Int): ExpectDSLWithResult {
            assertNotNull(result)
            assertEquals(
                rowCount,
                result!!.affectedRowCount(prop),
                "rowCountMap['$prop']"
            )
            return this
        }

        fun entity(block: EntityDSL.() -> Unit): ExpectDSLWithResult {
            if (throwable != null) {
                throw throwable!!
            }
            return entity(entityCount++, block)
        }

        private fun entity(index: Int, block: EntityDSL.() -> Unit): ExpectDSLWithResult {
            val item: MutationResultItem<*> = if (index == 0) {
                if (result is KSimpleSaveResult<*>) {
                    result
                } else {
                    (result as KBatchSaveResult<*>).items[0]
                }
            } else {
                (result as KBatchSaveResult<*>).items[index]
            }
            block(EntityDSL(index, item))
            return this
        }

        override fun close() {
            super.close()
            val actualEntityCount: Int = when (result) {
                is KSimpleSaveResult<*> -> 1
                is KBatchSaveResult<*> -> result.items.size
                else -> 0
            }
            assertEquals(
                entityCount,
                actualEntityCount,
                "entity.count"
            )
        }
    }

    protected class ExpectDSLWithValue<T>(
        executions: List<Execution>,
        throwable: Throwable?,
        private val value: T?
    ) : ExpectDSL(executions, throwable) {
        fun value(value: String): ExpectDSLWithValue<T> {
            assertContent(value, this.value?.toString())
            return this
        }

        override fun close() {
            super.close()
            assertEquals(true, value != null, "value")
        }
    }

    protected class StatementDSL internal constructor(
        private val index: Int,
        private val execution: Execution
    ) {
        fun sql(value: String) {
            nativeContentEquals(
                value,
                execution.sql,
                "statements[$index].sql"
            )
        }

        fun variables(vararg values: Any?) {
            batchVariables(0, *values)
            batches(1)
        }

        fun queryReason(reason: QueryReason) {
            expect(reason) {
                execution.queryReason
            }
        }

        fun batches(count: Int) {
            expect(
                count,
                "statements[$index].batches is illegal, expected $count, actual ${execution.variablesList.size}"
            ) {
                execution.variablesList.size
            }
        }

        fun batchVariables(batchIndex: Int, vararg values: Any?) {
            val actual = execution.variablesList[batchIndex]
            assertEquals(
                values.size,
                actual.size,
                "statements[$index].batch[$batchIndex].variables.size. " +
                    "expected ${values.contentToString()}, actual: $actual"
            )
            for (i in values.indices) {
                val expected = values[i]
                val actualValue = actual[i]
                if (expected is ByteArray) {
                    assertEquals(
                        expected.toList(),
                        (actualValue as? ByteArray)?.toList(),
                        "statements[$index].batch[$batchIndex].variables[$i]"
                    )
                } else if (expected is Array<*> && actualValue is Array<*>) {
                    assertEquals(
                        expected.toList(),
                        actualValue.toList(),
                        "statements[$index].batch[$batchIndex].variables[$i]"
                    )
                } else {
                    assertEquals(
                        expected,
                        actualValue,
                        "statements[$index].batch[$batchIndex].variables[$i]. " +
                            "expected ${values.contentToString()}, actual: $actual"
                    )
                }
            }
        }

        fun unorderedVariables(vararg values: Any?) {
            assertEquals(
                values.toSet(),
                execution.variablesList[0].toSet(),
                "statements[$index].variables."
            )
        }

        fun variables(block: List<Any?>.() -> Unit) {
            block(execution.variablesList[0])
        }
    }

    protected class ThrowableDSL internal constructor(private val throwable: Throwable?) {
        fun type(type: KClass<out Throwable>) {
            assertSame(type, throwable!!::class)
        }

        fun message(message: String?) {
            assertEquals(message, throwable!!.message)
        }

        fun detail(block: Throwable.() -> Unit) {
            block(throwable!!)
        }
    }

    protected class EntityDSL internal constructor(
        private val index: Int,
        private val item: MutationResultItem<*>
    ) {
        fun original(json: String) {
            nativeContentEquals(
                json,
                org.babyfish.jimmer.ImmutableObjects.toString(item.originalEntity),
                "originalEntities[$index]"
            )
        }

        fun modified(json: String) {
            nativeContentEquals(
                json,
                org.babyfish.jimmer.ImmutableObjects.toString(item.modifiedEntity),
                "modifiedEntities[$index]"
            )
        }
    }
}
