package org.babyfish.jimmer.sql.kt.impl

import org.babyfish.jimmer.sql.compat.PlatformStream
import org.babyfish.jimmer.sql.runtime.SqlConnection

import org.babyfish.jimmer.sql.ast.SelectionExecutable
import org.babyfish.jimmer.sql.kt.ast.KSelectionExecutable

internal class KSelectionExecutableImpl<R>(
    private val javaExecutable: SelectionExecutable<R>
) : KSelectionExecutable<R> {

    override fun execute(con: SqlConnection?): List<R> =
        javaExecutable.execute(con)

    override fun stream(con: SqlConnection?): PlatformStream<R> =
        javaExecutable.stream(con)
}
