package org.babyfish.jimmer.sql.runtime
import kotlin.jvm.JvmField
import kotlin.jvm.JvmStatic

import org.babyfish.jimmer.sql.db.SqlCommand
import org.babyfish.jimmer.sql.db.SqlFormatter as CommonSqlFormatter
import org.babyfish.jimmer.sql.db.SqlParameter
import org.babyfish.jimmer.sql.dialect.Dialect

/**
 * Native SQL formatter facade backed by the common formatter.
 */
class SqlFormatter private constructor(
    val indent: String,
    val listParamCountInLine: Int,
    private val pretty: Boolean
) {

    val isPretty: Boolean
        get() = pretty

    fun append(
        builder: StringBuilder,
        sql: String,
        variables: List<Any?>,
        variablePositions: List<Int>
    ) {
        append(builder, sql, variables, variablePositions, null)
    }

    fun append(
        builder: StringBuilder,
        sql: String,
        variables: List<Any?>,
        variablePositions: List<Int>,
        dialect: Dialect?
    ) {
        val parameters = variables.mapIndexed { index, value -> SqlParameter(index + 1, value) }
        val command = SqlCommand(sql, parameters)
        builder.append(
            if (pretty) CommonSqlFormatter.formatPretty(command)
            else CommonSqlFormatter.format(command)
        )
    }

    override fun equals(other: Any?): Boolean =
        other is SqlFormatter &&
            indent == other.indent &&
            listParamCountInLine == other.listParamCountInLine &&
            pretty == other.pretty

    override fun hashCode(): Int {
        var result = indent.hashCode()
        result = 31 * result + listParamCountInLine
        result = 31 * result + pretty.hashCode()
        return result
    }

    override fun toString(): String =
        "SqlFormatter{pretty=$pretty, indent='$indent', listParamCountInLine=$listParamCountInLine}"

    companion object {

        @JvmField
        val SIMPLE: SqlFormatter = SqlFormatter("", 10, false)

        @JvmField
        val PRETTY: SqlFormatter = SqlFormatter("    ", 10, true)

        @JvmField
        val INLINE_PRETTY: SqlFormatter = SqlFormatter("    ", 10, true)

        @JvmStatic
        fun pretty(indent: String?, listParamCountInLine: Int, maxVariableContentLength: Int): SqlFormatter =
            SqlFormatter(
                indent ?: "",
                listParamCountInLine.coerceAtLeast(1),
                true
            )

        @JvmStatic
        fun inlinePretty(indent: String?, listParamCountInLine: Int): SqlFormatter =
            SqlFormatter(
                indent ?: "",
                listParamCountInLine.coerceAtLeast(1),
                true
            )
    }
}
