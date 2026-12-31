package org.babyfish.jimmer.sql.exception

import org.babyfish.jimmer.meta.ImmutableProp
import org.babyfish.jimmer.meta.ImmutableType
import java.util.ArrayList
import java.util.Collections

open class DatabaseValidationException(
    items: List<@JvmSuppressWildcards Item>
) : ExecutionException(databaseValidationMessage(items)) {

    open val items: List<Item> = Collections.unmodifiableList(ArrayList(items))

    open class Item(
        open val type: ImmutableType,
        open val prop: ImmutableProp?,
        open val message: String
    ) {

        override fun toString(): String =
            "Item{" +
                "type=" + type +
                ", prop=" + prop +
                ", message='" + message + '\'' +
                '}'
    }
}

private fun databaseValidationMessage(items: List<DatabaseValidationException.Item>): String {
    val builder = StringBuilder("Failed to validate database: \n")
    for (item in items) {
        builder.append("- ")
        if (item.prop != null) {
            builder.append(item.prop)
        } else {
            builder.append(item.type)
        }
        builder.append(": ").append(item.message).append('\n')
    }
    return builder.toString()
}
