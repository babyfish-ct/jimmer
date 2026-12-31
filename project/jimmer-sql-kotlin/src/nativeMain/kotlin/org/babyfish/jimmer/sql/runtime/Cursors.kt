package org.babyfish.jimmer.sql.runtime

import org.babyfish.jimmer.sql.compat.PlatformThreadLocal

actual object Cursors {

    private val currentIdLocal = PlatformThreadLocal<Long>()

    actual fun currentCursorId(): Long? = currentIdLocal.get()

    actual fun setCurrentCursorId(cursorId: Long?): Long? {
        val oldValue = currentIdLocal.get()
        if (cursorId != null) {
            currentIdLocal.set(cursorId)
        } else {
            currentIdLocal.remove()
        }
        return oldValue
    }
}
