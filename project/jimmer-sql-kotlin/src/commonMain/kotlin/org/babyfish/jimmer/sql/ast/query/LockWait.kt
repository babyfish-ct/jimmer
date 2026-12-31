package org.babyfish.jimmer.sql.ast.query

abstract class LockWait {

    open fun getAsInt(): Int {
        throw UnsupportedOperationException("This lock wait has no timeout seconds")
    }

    private class BySeconds(
        val value: Int
    ) : LockWait() {

        override fun getAsInt(): Int = value

        override fun hashCode(): Int = value

        override fun equals(other: Any?): Boolean =
            other is BySeconds && value == other.value

        override fun toString(): String = "LockWait.seconds($value)"
    }

    companion object {
        val DEFAULT: LockWait = object : LockWait() {
            override fun toString(): String = "LockWait.DEFAULT"
        }
        val NO_WAIT: LockWait = object : LockWait() {
            override fun toString(): String = "LockWait.NO_WAIT"
        }
        val SKIP_LOCKED: LockWait = object : LockWait() {
            override fun toString(): String = "LockWait.SKIP_LOCKED"
        }
        fun seconds(value: Int): LockWait {
            if (value < 0) {
                throw IllegalArgumentException("The wait seconds cannot be negative")
            }
            if (value == 0) {
                return NO_WAIT
            }
            return BySeconds(value)
        }
    }
}
