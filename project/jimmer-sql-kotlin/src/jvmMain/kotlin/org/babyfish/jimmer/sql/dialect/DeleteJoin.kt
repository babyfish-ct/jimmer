package org.babyfish.jimmer.sql.dialect

import java.util.Objects

class DeleteJoin(val from: From) {

    override fun hashCode(): Int = Objects.hash(from)

    override fun equals(other: Any?): Boolean {
        if (this === other) return true
        if (other == null || javaClass != other.javaClass) return false
        val that = other as DeleteJoin
        return from == that.from
    }

    override fun toString(): String = "DeleteJoin{from=$from}"

    enum class From {
        AS_JOIN,
        AS_USING
    }
}
