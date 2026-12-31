package org.babyfish.jimmer.sql.dialect

import java.util.Objects

class UpdateJoin(joinedTableUpdatable: Boolean, from: From) {

    private var joinedTableUpdatable: Boolean = joinedTableUpdatable
    private var from: From = from

    fun isJoinedTableUpdatable(): Boolean = joinedTableUpdatable

    fun getFrom(): From = from

    override fun hashCode(): Int = Objects.hash(joinedTableUpdatable, from)

    override fun equals(other: Any?): Boolean {
        if (this === other) return true
        if (other == null || javaClass != other.javaClass) return false
        val that = other as UpdateJoin
        return joinedTableUpdatable == that.joinedTableUpdatable && from == that.from
    }

    override fun toString(): String =
        "UpdateJoin{joinedTableUpdatable=$joinedTableUpdatable, from=$from}"

    enum class From {
        UNNECESSARY,
        AS_ROOT,
        AS_JOIN
    }
}
