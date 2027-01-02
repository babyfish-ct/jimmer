package org.babyfish.jimmer.sql.kt.ast


import org.babyfish.jimmer.sql.runtime.SqlConnection
interface KExecutable<R> {
    fun execute(con: SqlConnection? = null): R
}
