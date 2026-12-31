package org.babyfish.jimmer.sql.ast

import java.sql.Connection
import java.util.stream.Stream

interface SelectionExecutable<R> : Executable<List<@JvmSuppressWildcards R>> {

    fun stream(): Stream<R> = stream(null)

    fun stream(con: Connection?): Stream<R>
}
