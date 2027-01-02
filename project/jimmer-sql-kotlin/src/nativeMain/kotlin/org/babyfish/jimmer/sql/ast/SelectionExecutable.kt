package org.babyfish.jimmer.sql.ast

import org.babyfish.jimmer.sql.compat.PlatformStream
import org.babyfish.jimmer.sql.runtime.SqlConnection

actual interface SelectionExecutable<R> : Executable<List<R>> {

    actual fun stream(con: SqlConnection?): PlatformStream<R>
}
