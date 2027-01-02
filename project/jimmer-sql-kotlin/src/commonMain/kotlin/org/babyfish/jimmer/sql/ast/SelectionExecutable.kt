package org.babyfish.jimmer.sql.ast

import org.babyfish.jimmer.sql.compat.PlatformStream
import org.babyfish.jimmer.sql.runtime.SqlConnection

expect interface SelectionExecutable<R> : Executable<List<R>> {

    fun stream(con: SqlConnection?): PlatformStream<R>
}

fun <R> SelectionExecutable<R>.stream(): PlatformStream<R> = stream(null)
