package org.babyfish.jimmer.sql.runtime

import org.babyfish.jimmer.sql.dialect.Dialect
import java.util.Objects

class SqlFormatter private constructor(
    private val prettySqlAppender: PrettySqlAppender?,
    val indent: String,
    val listParamCountInLine: Int,
) {

    protected constructor() : this(null, "", 10)

    protected constructor(
        indent: String?,
        listParamCountInLine: Int,
        maxVariableContentLength: Int,
    ) : this(
        if (maxVariableContentLength == -1) {
            PrettySqlAppender.inline()
        } else {
            PrettySqlAppender.comment(maxVariableContentLength.coerceAtLeast(10))
        },
        indent ?: "",
        listParamCountInLine.coerceAtLeast(1),
    )

    val isPretty: Boolean
        get() = prettySqlAppender != null

    fun append(
        builder: StringBuilder,
        sql: String,
        variables: List<@JvmSuppressWildcards Any?>,
        variablePositions: List<@JvmSuppressWildcards Int>,
    ) {
        append(builder, sql, variables, variablePositions, null)
    }

    fun append(
        builder: StringBuilder,
        sql: String,
        variables: List<@JvmSuppressWildcards Any?>,
        variablePositions: List<@JvmSuppressWildcards Int>,
        dialect: Dialect?,
    ) {
        if (prettySqlAppender == null) {
            builder.append(sql)
        } else {
            prettySqlAppender.append(builder, sql, variables, variablePositions, dialect)
        }
    }

    override fun equals(other: Any?): Boolean {
        if (this === other) return true
        if (other == null || javaClass != other.javaClass) return false
        other as SqlFormatter
        if (listParamCountInLine != other.listParamCountInLine) return false
        if (prettySqlAppender != other.prettySqlAppender) return false
        return indent == other.indent
    }

    override fun hashCode(): Int {
        var result = Objects.hashCode(prettySqlAppender)
        result = 31 * result + indent.hashCode()
        result = 31 * result + listParamCountInLine
        return result
    }

    override fun toString(): String =
        "SqlFormatter{" +
            "prettySqlAppender=" + prettySqlAppender +
            ", indent='" + indent + '\'' +
            ", listParamCountInLine=" + listParamCountInLine +
            '}'

    companion object {

        @JvmField
        val SIMPLE: SqlFormatter = SqlFormatter()

        @JvmField
        val PRETTY: SqlFormatter = SqlFormatter("    ", 10, PrettySqlAppender.DEFAULT_MAX_VARIABLE_LENGTH)

        @JvmField
        val INLINE_PRETTY: SqlFormatter = SqlFormatter("    ", 10, -1)

        @JvmStatic
        fun pretty(indent: String?, listParamCountInLine: Int, maxVariableContentLength: Int): SqlFormatter =
            SqlFormatter(indent, listParamCountInLine, maxVariableContentLength.coerceAtLeast(10))

        @JvmStatic
        fun inlinePretty(indent: String?, listParamCountInLine: Int): SqlFormatter =
            SqlFormatter(indent, listParamCountInLine, -1)
    }
}
