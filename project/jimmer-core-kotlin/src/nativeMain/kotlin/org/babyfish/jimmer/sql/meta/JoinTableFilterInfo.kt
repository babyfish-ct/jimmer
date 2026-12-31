package org.babyfish.jimmer.sql.meta

import org.babyfish.jimmer.compat.PlatformClass

open class JoinTableFilterInfo(
    open val columnName: String,
    open val type: PlatformClass<*>,
    open val values: List<Any?>
) {

    override fun equals(other: Any?): Boolean {
        if (this === other) return true
        if (other == null || this::class != other::class) return false
        other as JoinTableFilterInfo
        return columnName == other.columnName &&
            type == other.type &&
            values == other.values
    }

    override fun hashCode(): Int {
        var result = columnName.hashCode()
        result = 31 * result + type.hashCode()
        result = 31 * result + values.hashCode()
        return result
    }

    override fun toString(): String =
        "JoinTableFilterInfo{columnName='$columnName', type=$type, values=$values}"
}
