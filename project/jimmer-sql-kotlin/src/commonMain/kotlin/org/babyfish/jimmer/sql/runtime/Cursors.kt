package org.babyfish.jimmer.sql.runtime

expect object Cursors {
    fun currentCursorId(): Long?
    fun setCurrentCursorId(cursorId: Long?): Long?
}
