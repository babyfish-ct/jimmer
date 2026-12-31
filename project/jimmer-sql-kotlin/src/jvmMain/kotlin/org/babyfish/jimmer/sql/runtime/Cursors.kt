package org.babyfish.jimmer.sql.runtime

object Cursors {

    private val CURRENT_ID_LOCAL = ThreadLocal<Long>()

    @JvmStatic
    fun currentCursorId(): Long? = CURRENT_ID_LOCAL.get()

    @JvmStatic
    fun setCurrentCursorId(cursorId: Long?): Long? {
        val oldValue = CURRENT_ID_LOCAL.get()
        if (cursorId != null) {
            CURRENT_ID_LOCAL.set(cursorId)
        } else {
            CURRENT_ID_LOCAL.remove()
        }
        return oldValue
    }
}
