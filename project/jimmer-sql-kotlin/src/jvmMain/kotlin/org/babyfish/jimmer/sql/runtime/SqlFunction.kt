package org.babyfish.jimmer.sql.runtime

import java.sql.SQLException

fun interface SqlFunction<T, R> {

    @Throws(SQLException::class)
    fun apply(value: T, args: Executor.Args<R>): R
}
