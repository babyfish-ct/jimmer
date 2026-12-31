package org.babyfish.jimmer.sql.dialect

interface PaginationContext {

    fun getLimit(): Int

    fun getOffset(): Long

    fun isIdOnly(): Boolean

    fun origin(): PaginationContext

    fun space(): PaginationContext

    fun newLine(): PaginationContext

    fun sql(sql: String): PaginationContext

    fun variable(value: Any): PaginationContext
}
