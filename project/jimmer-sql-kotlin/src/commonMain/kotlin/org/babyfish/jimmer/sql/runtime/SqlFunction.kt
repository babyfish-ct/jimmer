package org.babyfish.jimmer.sql.runtime

fun interface SqlFunction<T, R> {

    fun apply(value: T, args: Executor.Args<R>): R
}
