package org.babyfish.jimmer.sql.runtime

actual object Cursors {

    private val CURRENT_ID_LOCAL = ThreadLocal<Long>()

    @JvmStatic
    actual fun currentCursorId(): Long? = CURRENT_ID_LOCAL.get()

    @JvmStatic
    actual fun setCurrentCursorId(cursorId: Long?): Long? {
        val oldValue = CURRENT_ID_LOCAL.get()
        if (cursorId != null) {
            CURRENT_ID_LOCAL.set(cursorId)
        } else {
            CURRENT_ID_LOCAL.remove()
        }
        return oldValue
    }
}
