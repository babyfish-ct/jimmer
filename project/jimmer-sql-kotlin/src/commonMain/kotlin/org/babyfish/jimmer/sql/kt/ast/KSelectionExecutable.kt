package org.babyfish.jimmer.sql.kt.ast

import org.babyfish.jimmer.sql.runtime.SqlConnection
import org.babyfish.jimmer.sql.compat.PlatformStream

interface KSelectionExecutable<R> : KExecutable<List<R>> {

    fun stream(con: SqlConnection? = null): PlatformStream<R>
}
