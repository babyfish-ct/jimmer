package org.babyfish.jimmer.sql.db

/** Immutable ordered SQL parameter collection. */
class ParameterList private constructor(
    private val values: List<SqlParameter>
) : Iterable<SqlParameter> {

    val size: Int
        get() = values.size

    fun isEmpty(): Boolean = values.isEmpty()

    operator fun get(index: Int): SqlParameter = values[index]

    fun asList(): List<SqlParameter> = values

    fun plus(parameter: SqlParameter): ParameterList =
        ParameterList(values + parameter)

    override fun iterator(): Iterator<SqlParameter> = values.iterator()

    override fun equals(other: Any?): Boolean =
        other is ParameterList && values == other.values

    override fun hashCode(): Int = values.hashCode()

    override fun toString(): String = values.toString()

    companion object {
        val EMPTY: ParameterList = ParameterList(emptyList())

        fun of(vararg parameters: SqlParameter): ParameterList =
            ParameterList(parameters.toList())

        fun of(parameters: List<SqlParameter>): ParameterList =
            if (parameters.isEmpty()) EMPTY else ParameterList(parameters.toList())
    }
}

/** Immutable SQL text fragment together with its parameter list. */
data class SqlFragment(
    val sql: String,
    val parameters: ParameterList = ParameterList.EMPTY
) {
    fun toCommand(): SqlCommand = SqlCommand(sql, parameters.asList())
}

/** Result of SQL preview formatting without touching a database. */
data class SqlPreviewResult(
    val command: SqlCommand,
    val formattedSql: String
) {
    val sql: String
        get() = command.sql

    val parameters: List<SqlParameter>
        get() = command.parameters
}

/**
 * Database-independent rendering context. AST nodes and dialects render into this
 * context and obtain a parameterized [SqlCommand].
 */
class SqlRenderContext(
    val dialectName: String? = null
) {
    private val builder = SqlCommandBuilder()

    val parameterList: ParameterList
        get() = ParameterList.of(builder.build().parameters)

    fun append(text: String): SqlRenderContext {
        builder.append(text)
        return this
    }

    fun append(ch: Char): SqlRenderContext {
        builder.append(ch)
        return this
    }

    fun space(): SqlRenderContext {
        builder.space()
        return this
    }

    fun newLine(): SqlRenderContext {
        builder.newLine()
        return this
    }

    fun indent(level: Int): SqlRenderContext {
        builder.indent(level)
        return this
    }

    fun appendFragment(fragment: SqlFragment): SqlRenderContext {
        builder.append(fragment.sql)
        for (parameter in fragment.parameters) {
            builder.addParameter(parameter.value, parameter.type)
        }
        return this
    }

    fun appendCommand(command: SqlCommand): SqlRenderContext {
        builder.append(command.sql)
        for (parameter in command.parameters) {
            builder.addParameter(parameter.value, parameter.type)
        }
        return this
    }

    fun bind(value: Any?, type: DbType? = null): SqlRenderContext {
        builder.parameter(value, type)
        return this
    }

    fun bindSql(sqlText: String, value: Any?, type: DbType? = null): SqlRenderContext {
        builder.appendPlaceholder(sqlText, value, type)
        return this
    }

    fun buildCommand(): SqlCommand = builder.build()

    fun preview(pretty: Boolean = false): SqlPreviewResult {
        val command = buildCommand()
        return SqlPreviewResult(
            command,
            if (pretty) SqlFormatter.formatPretty(command) else SqlFormatter.format(command)
        )
    }

    override fun toString(): String = builder.toString()
}

/**
 * Dependency-free SQL formatter used for logs and preview tests. It never
 * invokes driver-specific value conversion.
 */
object SqlFormatter {

    fun format(command: SqlCommand): String =
        format(command.sql, command.parameters)

    fun format(sql: String, parameters: List<SqlParameter>): String {
        if (parameters.isEmpty()) return sql
        val byIndex = parameters.associateBy { it.index }
        val out = StringBuilder(sql.length + parameters.size * 8)
        var index = 1
        var quote: Char? = null
        var i = 0
        while (i < sql.length) {
            val ch = sql[i]
            if (quote != null) {
                out.append(ch)
                if (ch == quote) {
                    if (i + 1 < sql.length && sql[i + 1] == quote) {
                        out.append(sql[i + 1])
                        i++
                    } else {
                        quote = null
                    }
                }
                i++
                continue
            }
            if (ch == '\'' || ch == '"' || ch == '`') {
                quote = ch
                out.append(ch)
                i++
                continue
            }
            if (ch == '?') {
                val parameter = byIndex[index]
                out.append(if (parameter != null) formatParameter(parameter) else "?")
                index++
            } else {
                out.append(ch)
            }
            i++
        }
        return out.toString()
    }

    fun formatPretty(command: SqlCommand): String =
        Regex(",\\s*").replace(format(command)) { ",\n  " }

    private fun formatParameter(parameter: SqlParameter): String {
        val value = parameter.value ?: return "null"
        return when (value) {
            is Boolean -> if (value) "true" else "false"
            is Number -> value.toString()
            is Char -> "'" + escape(value.toString()) + "'"
            is String -> "'" + escape(value) + "'"
            is ByteArray -> "'0x" + value.joinToString("") { byte ->
                val v = byte.toInt() and 0xFF
                "0123456789abcdef"[(v ushr 4) and 0xF].toString() +
                    "0123456789abcdef"[v and 0xF]
            } + "'"
            else -> "'" + escape(value.toString()) + "'"
        }
    }

    private fun escape(text: String): String =
        text.replace("'", "''")
}
