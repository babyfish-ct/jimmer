package org.babyfish.jimmer.sql.ast.impl.query

import org.babyfish.jimmer.sql.ast.tuple.Tuple3
import org.babyfish.jimmer.sql.dialect.PaginationContext
import org.babyfish.jimmer.sql.runtime.SqlFormatter

open class PaginationContextImpl(
    private val sqlFormatter: SqlFormatter,
    private val limit: Int,
    private val offset: Long,
    private val originSql: String,
    private val originVariables: List<Any?>,
    private val originVariablePositions: List<Int>?,
    private val idOnly: Boolean
) : PaginationContext {

    private val builder = StringBuilder()

    private val variables = ArrayList<Any?>()

    private val variablePositions: MutableList<Int>? =
        if (originVariablePositions != null) {
            ArrayList()
        } else {
            null
        }

    private var originApplied = false

    override fun getLimit(): Int {
        return limit
    }

    override fun getOffset(): Long {
        return offset
    }

    override fun isIdOnly(): Boolean {
        return idOnly
    }

    override fun origin(): PaginationContext {
        if (originApplied) {
            throw IllegalStateException("origin() can only be called once")
        }
        builder.append(originSql)
        variables.addAll(originVariables)
        if (variablePositions != null && originVariablePositions != null) {
            variablePositions.addAll(originVariablePositions)
        }
        originApplied = true
        return this
    }

    override fun space(): PaginationContext {
        if (sqlFormatter.isPretty) {
            builder.append('\n')
        } else {
            builder.append(' ')
        }
        return this
    }

    override fun newLine(): PaginationContext {
        if (sqlFormatter.isPretty) {
            builder.append('\n')
        }
        return this
    }

    override fun sql(sql: String): PaginationContext {
        builder.append(sql)
        return this
    }

    override fun variable(value: Any): PaginationContext {
        if (!originApplied) {
            throw IllegalStateException("Cannot add variables before the origin() is called")
        }
        builder.append("?")
        variables.add(value)
        if (variablePositions != null) {
            variablePositions.add(builder.length)
        }
        return this
    }

    fun build(): Tuple3<String, List<Any?>, List<Int>?> {
        if (!originApplied) {
            throw IllegalStateException("origin() has not been called")
        }
        return Tuple3(builder.toString(), variables, variablePositions)
    }
}
