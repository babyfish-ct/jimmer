@file:OptIn(kotlin.uuid.ExperimentalUuidApi::class)

package org.babyfish.jimmer.sql.kt.common

import org.babyfish.jimmer.json.JimmerJson
import org.babyfish.jimmer.runtime.ImmutableSpi
import org.babyfish.jimmer.sql.ast.mutation.QueryReason
import org.babyfish.jimmer.sql.ast.tuple.*
import org.babyfish.jimmer.sql.db.DbConnection
import org.babyfish.jimmer.sql.db.DbExecutor
import org.babyfish.jimmer.sql.db.DbResultSet
import org.babyfish.jimmer.sql.db.DefaultDbExecutor
import org.babyfish.jimmer.sql.db.SqlCommand
import org.babyfish.jimmer.sql.db.k8c.K8cConnectionProvider
import org.babyfish.jimmer.sql.db.k8c.k8cTestConnectionProvider
import org.babyfish.jimmer.sql.kt.KSqlClient
import org.babyfish.jimmer.sql.kt.cfg.KSqlClientDsl
import org.babyfish.jimmer.sql.kt.newKSqlClient
import kotlin.random.Random
import kotlin.test.assertEquals
import kotlin.test.fail

abstract class AbstractTest {

    protected class Execution internal constructor(
        val sql: String,
        val queryReason: QueryReason,
        val variablesList: MutableList<List<Any?>>
    )

    protected val executions: List<Execution>
        get() = _executions

    private val _executions = mutableListOf<Execution>()

    private val databaseUrl: String =
        "k8c:sqlite:////tmp/jimmer_native_official_${Random.nextInt(1, Int.MAX_VALUE)}.db"

    protected val databaseProvider: K8cConnectionProvider = k8cTestConnectionProvider(databaseUrl)

    private val recordingExecutor: RecordingDbExecutor = RecordingDbExecutor(_executions)

    protected val sqlClient: KSqlClient = sqlClient()

    protected open fun sqlClient(block: KSqlClientDsl.() -> Unit = {}): KSqlClient =
        newKSqlClient {
            setConnectionProvider(databaseProvider)
            setExecutor(recordingExecutor)
            block()
        }

    protected fun clearExecutions() {
        _executions.clear()
    }

    protected fun resetDatabase() {
        val connection = databaseProvider.openConnection()
        try {
            for (statement in NativeOfficialDatabase.statements) {
                val prepared = connection.prepareStatement(statement)
                try {
                    prepared.executeUpdate()
                } finally {
                    prepared.close()
                }
            }
        } finally {
            connection.close()
        }
    }

    protected fun contentEquals(
        expect: String,
        actual: String,
        message: String? = null
    ) {
        nativeContentEquals(expect, actual, message)
    }

    protected fun assertJsonEquals(
        expect: String,
        actual: String,
        message: String? = null
    ) {
        val normalizedExpected = normalizeExpected(expect)
        val expectedValue = JimmerJson.parseJson(normalizedExpected)
        val actualValue = JimmerJson.parseJson(actual)
        if (!jsonEquals(expectedValue, actualValue)) {
            assertEquals(
                JimmerJson.serializeJson(expectedValue),
                JimmerJson.serializeJson(actualValue),
                message
            )
        }
    }

    protected fun normalizeExpected(text: String): String =
        text.replace("\r", "").replace("\n", "").replace("--->", "")

    private class RecordingDbExecutor(
        private val executions: MutableList<Execution>
    ) : DbExecutor {

        private val delegate = DefaultDbExecutor()

        private fun record(command: SqlCommand) {
            executions.add(
                Execution(
                    command.sql,
                    QueryReason.NONE,
                    mutableListOf(command.parameters.map { it.value })
                )
            )
        }

        override fun <T> executeQuery(
            connection: DbConnection,
            command: SqlCommand,
            mapper: (DbResultSet) -> T
        ): T? {
            record(command)
            return delegate.executeQuery(connection, command, mapper)
        }

        override fun executeUpdate(connection: DbConnection, command: SqlCommand): Int {
            record(command)
            return delegate.executeUpdate(connection, command)
        }

        override fun forEachQuery(
            connection: DbConnection,
            command: SqlCommand,
            consumer: (DbResultSet) -> Unit
        ): Int {
            record(command)
            return delegate.forEachQuery(connection, command, consumer)
        }

        override fun executeBatch(connection: DbConnection, command: SqlCommand): List<Int> {
            if (command.batchParameters.isEmpty()) {
                record(command)
            } else {
                executions.add(
                    Execution(
                        command.sql,
                        QueryReason.NONE,
                        command.batchParameters.mapTo(mutableListOf()) { row ->
                            row.map { it.value }
                        }
                    )
                )
            }
            return delegate.executeBatch(connection, command)
        }
    }
}

internal fun nativeContentEquals(
    expect: String,
    actual: String,
    message: String? = null
) {
    val normalizedExpected = expect
        .replace("\r", "")
        .replace("\n", "")
        .replace("--->", "")
    try {
        val expectedJson = JimmerJson.parseJson(normalizedExpected)
        val actualJson = JimmerJson.parseJson(actual)
        if (!jsonEquals(expectedJson, actualJson)) {
            assertEquals(
                JimmerJson.serializeJson(expectedJson),
                JimmerJson.serializeJson(actualJson),
                message
            )
        }
    } catch (_: Exception) {
        assertEquals(normalizedExpected, actual, message)
    }
}

internal fun rowValueToJson(value: Any?): Any? = when (value) {
    null -> null
    is ImmutableSpi -> JimmerJson.parseJson(org.babyfish.jimmer.ImmutableObjects.toString(value))
    is Tuple2<*, *> -> linkedMapOf("_1" to rowValueToJson(value._1), "_2" to rowValueToJson(value._2))
    is Tuple3<*, *, *> -> linkedMapOf(
        "_1" to rowValueToJson(value._1),
        "_2" to rowValueToJson(value._2),
        "_3" to rowValueToJson(value._3)
    )
    is Tuple4<*, *, *, *> -> linkedMapOf(
        "_1" to rowValueToJson(value._1),
        "_2" to rowValueToJson(value._2),
        "_3" to rowValueToJson(value._3),
        "_4" to rowValueToJson(value._4)
    )
    is Tuple5<*, *, *, *, *> -> linkedMapOf(
        "_1" to rowValueToJson(value._1),
        "_2" to rowValueToJson(value._2),
        "_3" to rowValueToJson(value._3),
        "_4" to rowValueToJson(value._4),
        "_5" to rowValueToJson(value._5)
    )
    is Tuple6<*, *, *, *, *, *> -> linkedMapOf(
        "_1" to rowValueToJson(value._1),
        "_2" to rowValueToJson(value._2),
        "_3" to rowValueToJson(value._3),
        "_4" to rowValueToJson(value._4),
        "_5" to rowValueToJson(value._5),
        "_6" to rowValueToJson(value._6)
    )
    is Tuple7<*, *, *, *, *, *, *> -> linkedMapOf(
        "_1" to rowValueToJson(value._1),
        "_2" to rowValueToJson(value._2),
        "_3" to rowValueToJson(value._3),
        "_4" to rowValueToJson(value._4),
        "_5" to rowValueToJson(value._5),
        "_6" to rowValueToJson(value._6),
        "_7" to rowValueToJson(value._7)
    )
    is Tuple8<*, *, *, *, *, *, *, *> -> linkedMapOf(
        "_1" to rowValueToJson(value._1),
        "_2" to rowValueToJson(value._2),
        "_3" to rowValueToJson(value._3),
        "_4" to rowValueToJson(value._4),
        "_5" to rowValueToJson(value._5),
        "_6" to rowValueToJson(value._6),
        "_7" to rowValueToJson(value._7),
        "_8" to rowValueToJson(value._8)
    )
    is Tuple9<*, *, *, *, *, *, *, *, *> -> linkedMapOf(
        "_1" to rowValueToJson(value._1),
        "_2" to rowValueToJson(value._2),
        "_3" to rowValueToJson(value._3),
        "_4" to rowValueToJson(value._4),
        "_5" to rowValueToJson(value._5),
        "_6" to rowValueToJson(value._6),
        "_7" to rowValueToJson(value._7),
        "_8" to rowValueToJson(value._8),
        "_9" to rowValueToJson(value._9)
    )
    is org.babyfish.jimmer.Page<*> -> linkedMapOf(
        "rows" to value.rows.map { rowValueToJson(it) },
        "totalRowCount" to value.totalRowCount,
        "totalPageCount" to value.totalPageCount
    )
    is org.babyfish.jimmer.Slice<*> -> linkedMapOf(
        "rows" to value.rows.map { rowValueToJson(it) },
        "isHead" to value.isHead,
        "isTail" to value.isTail
    )
    is Iterable<*> -> value.map { rowValueToJson(it) }
    is Array<*> -> value.map { rowValueToJson(it) }
    is Map<*, *> -> value.entries.associate { it.key.toString() to rowValueToJson(it.value) }
    else -> value
}

internal fun jsonEquals(expected: Any?, actual: Any?): Boolean {
    if (expected == null || actual == null) return expected == actual
    if (expected is Number && actual is Number) {
        return expected.toDouble() == actual.toDouble()
    }
    if (expected is Map<*, *> && actual is Map<*, *>) {
        if (expected.size != actual.size) return false
        for ((key, value) in expected) {
            if (!actual.containsKey(key)) return false
            if (!jsonEquals(value, actual[key])) return false
        }
        return true
    }
    if (expected is List<*> && actual is List<*>) {
        if (expected.size != actual.size) return false
        for (index in expected.indices) {
            if (!jsonEquals(expected[index], actual[index])) return false
        }
        return true
    }
    return expected == actual
}

internal fun assertContent(expected: String, actual: Any?) {
    val normalized = expected.replace("--->", "").replace("\r", "").replace("\n", "")
    val actualString = actual?.toString() ?: ""
    try {
        val expectedJson = JimmerJson.parseJson(normalized)
        val actualJson = JimmerJson.parseJson(actualString)
        if (!jsonEquals(expectedJson, actualJson)) {
            fail("expected:<$normalized> but was:<$actualString>")
        }
    } catch (_: Exception) {
        if (normalized != actualString) {
            fail("expected:<$normalized> but was:<$actualString>")
        }
    }
}
