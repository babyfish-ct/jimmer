package org.babyfish.jimmer.sql.kt.common

import org.babyfish.jimmer.json.JimmerJson
import org.babyfish.jimmer.sql.kt.ast.query.KTypedRootQuery
import org.babyfish.jimmer.sql.runtime.SqlConnection
import kotlin.math.max
import kotlin.test.assertEquals
import kotlin.test.assertFalse

abstract class AbstractQueryTest : AbstractTest() {

    private var maxStatementIndex: Int = -1

    private var rows: List<Any?> = emptyList()

    protected open fun <R> executeAndExpect(
        query: KTypedRootQuery<R>,
        block: QueryTestContext<R>.() -> Unit
    ) {
        clearExecutions()
        rows = emptyList()
        maxStatementIndex = -1
        resetDatabase()
        rows = query.execute(null)
        block(QueryTestContext(0))
        assertEquals(
            maxStatementIndex + 1,
            executions.size,
            "statement count"
        )
    }

    protected open fun <T> connectAndExpect(
        func: (SqlConnection) -> T,
        block: QueryTestContext<T>.() -> Unit
    ) {
        clearExecutions()
        rows = emptyList()
        maxStatementIndex = -1
        resetDatabase()
        val dbConnection = databaseProvider.openConnection()
        try {
            val result = func(dbConnection)
            rows = if (result is List<*>) {
                result
            } else {
                listOf(result)
            }
        } finally {
            dbConnection.close()
        }
        block(QueryTestContext(0))
        assertEquals(
            maxStatementIndex + 1,
            executions.size,
            "statement count"
        )
    }

    protected inner class QueryTestContext<R> internal constructor(private val index: Int) {

        fun statement(index: Int): QueryTestContext<R> = QueryTestContext(index)

        fun sql(sql: String): QueryTestContext<R> {
            maxStatementIndex = max(maxStatementIndex, index)
            assertFalse(executions.isEmpty(), "Not sql history")
            contentEquals(
                sql,
                executions[index].sql,
                "statements[$index].sql"
            )
            return this
        }

        fun batchVariables(batchIndex: Int, variables: List<Any?>) {
            assertFalse(executions.isEmpty(), "Not sql history")
            val actual = executions[index].variablesList[batchIndex]
            assertEquals(
                variables.size,
                actual.size,
                "statements[$index].batch[$batchIndex].variables.size"
            )
            for (i in variables.indices) {
                assertEquals(
                    variables[i],
                    actual[i],
                    "statements[$index].batch[$batchIndex].variables[$i]"
                )
            }
        }

        fun variables(variables: Set<Any?>) {
            assertFalse(executions.isEmpty(), "Not sql history")
            assertEquals(
                variables,
                executions[index].variablesList[0].toSet(),
                "statements[$index].variables"
            )
        }

        fun variables(vararg variables: Any?) {
            variables(variables.toList())
        }

        fun variables(variables: List<Any?>) {
            batchVariables(0, variables)
        }

        @Suppress("UNCHECKED_CAST")
        fun rows(block: (List<R>) -> Unit) {
            block(rows as List<R>)
        }

        fun rows(expected: List<R>) {
            assertEquals(expected, this@AbstractQueryTest.rows)
        }

        @Suppress("UNCHECKED_CAST")
        fun row(index: Int, block: (R) -> Unit): QueryTestContext<R> {
            block(rows[index] as R)
            return this
        }

        fun row(index: Int): R = rows[index] as R

        fun rows(json: String): QueryTestContext<R> {
            val actualJson = JimmerJson.serializeJson(rows.map { rowValueToJson(it) })
            assertJsonEquals(json, actualJson)
            return this
        }

        fun rows(count: Int): QueryTestContext<R> {
            assertEquals(count, rows.size)
            return this
        }
    }

    companion object {
        protected fun expectJson(json: String, obj: Any) {
            val normalized = json.replace("--->", "").replace("\r", "").replace("\n", "")
            val actual = obj.toString()
            try {
                if (!jsonEquals(JimmerJson.parseJson(normalized), JimmerJson.parseJson(actual))) {
                    assertEquals(normalized, actual)
                }
            } catch (_: Exception) {
                assertEquals(normalized, actual.replace("\r", "").replace("\n", ""))
            }
        }
    }
}
