package org.babyfish.jimmer.sql.dialect

class DeleteJoin(val from: From) {

    override fun hashCode(): Int = from.hashCode()

    override fun equals(other: Any?): Boolean {
        if (this === other) return true
        if (other == null || this::class != other::class) return false
        val that = other as DeleteJoin
        return from == that.from
    }

    override fun toString(): String = "DeleteJoin{from=$from}"

    enum class From {
        AS_JOIN,
        AS_USING
    }
}
