package org.babyfish.jimmer.sql.db

/**
 * Database-independent SQL text and parameter accumulator.
 * Dialects and AST renderers write SQL fragments here and produce [SqlCommand].
 */
class SqlCommandBuilder {

    private val sql = StringBuilder()
    private val parameters = mutableListOf<SqlParameter>()

    val length: Int
        get() = sql.length

    val parameterCount: Int
        get() = parameters.size

    fun append(text: String): SqlCommandBuilder {
        sql.append(text)
        return this
    }

    fun append(ch: Char): SqlCommandBuilder {
        sql.append(ch)
        return this
    }

    fun appendSql(other: SqlCommandBuilder): SqlCommandBuilder {
        sql.append(other.sql)
        for (parameter in other.parameters) {
            parameters.add(
                SqlParameter(
                    parameters.size + 1,
                    parameter.value,
                    parameter.type
                )
            )
        }
        return this
    }

    fun space(): SqlCommandBuilder = append(' ')

    fun newLine(): SqlCommandBuilder = append('\n')

    fun indent(level: Int): SqlCommandBuilder {
        repeat(level) { append("  ") }
        return this
    }

    fun parameter(value: Any?, type: DbType? = null): SqlCommandBuilder {
        addParameter(value, type)
        sql.append('?')
        return this
    }

    fun addParameter(value: Any?, type: DbType? = null): SqlCommandBuilder {
        parameters.add(SqlParameter(parameters.size + 1, value, type))
        return this
    }

    fun appendPlaceholder(sqlText: String, value: Any?, type: DbType? = null): SqlCommandBuilder {
        parameters.add(SqlParameter(parameters.size + 1, value, type))
        sql.append(sqlText)
        return this
    }

    fun appendQualifiedName(vararg parts: String): SqlCommandBuilder {
        for (i in parts.indices) {
            if (i != 0) append('.')
            append(parts[i])
        }
        return this
    }

    fun build(): SqlCommand = SqlCommand(sql.toString(), parameters.toList())

    override fun toString(): String = sql.toString()
}
