package org.babyfish.jimmer.sql.kt.impl

import org.babyfish.jimmer.sql.runtime.SqlConnection

import org.babyfish.jimmer.sql.ast.Executable
import org.babyfish.jimmer.sql.kt.ast.KExecutable

internal class KExecutableImpl<R>(
    private val javaExecutable: Executable<R>
) : KExecutable<R> {

    override fun execute(con: SqlConnection?): R =
        javaExecutable.execute(con)
}
