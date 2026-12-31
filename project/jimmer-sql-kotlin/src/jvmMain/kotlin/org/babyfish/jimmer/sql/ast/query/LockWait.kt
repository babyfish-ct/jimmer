package org.babyfish.jimmer.sql.ast.query

import java.util.function.IntSupplier

abstract class LockWait {

    private class BySeconds(
        @JvmField val value: Int
    ) : LockWait(), IntSupplier {

        override fun getAsInt(): Int = value

        override fun hashCode(): Int = value

        override fun equals(other: Any?): Boolean =
            other is BySeconds && value == other.value

        override fun toString(): String = "LockWait.seconds($value)"
    }

    companion object {

        @JvmField
        val DEFAULT: LockWait = object : LockWait() {
            override fun toString(): String = "LockWait.DEFAULT"
        }

        @JvmField
        val NO_WAIT: LockWait = object : LockWait() {
            override fun toString(): String = "LockWait.NO_WAIT"
        }

        @JvmField
        val SKIP_LOCKED: LockWait = object : LockWait() {
            override fun toString(): String = "LockWait.SKIP_LOCKED"
        }

        @JvmStatic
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
