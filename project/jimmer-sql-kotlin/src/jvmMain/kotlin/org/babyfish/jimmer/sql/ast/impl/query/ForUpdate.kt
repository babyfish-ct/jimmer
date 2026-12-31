package org.babyfish.jimmer.sql.ast.impl.query

import org.babyfish.jimmer.sql.ast.query.LockMode
import org.babyfish.jimmer.sql.ast.query.LockWait

class ForUpdate(lockMode: LockMode?, lockWait: LockWait?) {

    private val lockMode: LockMode

    private val lockWait: LockWait

    init {
        val mode = lockMode ?: LockMode.UPDATE
        val wait = lockWait ?: LockWait.DEFAULT
        if (mode.isShared && wait == LockWait.SKIP_LOCKED) {
            throw IllegalArgumentException("shared lock mode cannot work with skip locked")
        }
        this.lockMode = mode
        this.lockWait = wait
    }

    fun getLockMode(): LockMode = lockMode

    fun getLockWait(): LockWait = lockWait

    override fun hashCode(): Int {
        var result = lockMode.hashCode()
        result = 31 * result + lockWait.hashCode()
        return result
    }

    override fun equals(other: Any?): Boolean {
        if (other !is ForUpdate) return false
        return lockMode == other.lockMode && lockWait == other.lockWait
    }

    override fun toString(): String =
        "ForUpdate{lockMode=$lockMode, lockWait=$lockWait}"

    companion object {

        @JvmStatic
        fun combine(a: ForUpdate?, b: ForUpdate?): ForUpdate? {
            if (a == null) {
                return b
            }
            if (b == null) {
                return a
            }
            if (a == b) {
                return a
            }
            throw IllegalArgumentException(
                "Conflict ForUpdate, \"" +
                    a +
                    "\" and \"" +
                    b +
                    "\""
            )
        }
    }
}
