package org.babyfish.jimmer.sql.meta

import org.babyfish.jimmer.json.Node
import org.babyfish.jimmer.meta.ImmutableProp
import org.babyfish.jimmer.meta.ModelException
import org.babyfish.jimmer.sql.JoinTable
import java.util.ArrayList
import java.util.Collections
import java.util.TreeSet
import java.util.function.Function

open class JoinTableFilterInfo(
    open val columnName: String,
    open val type: Class<*>,
    open val values: List<@JvmSuppressWildcards Any?>
) {

    private val jsonNodeValueGetter: Function<Node, Any?>

    init {
        if (!type.isPrimitive && type != String::class.java) {
            throw IllegalArgumentException("type must be primitive or String")
        }
        jsonNodeValueGetter = if (Boolean::class.java == type) {
            Function { node -> castToBoolean(node) }
        } else {
            Function { node -> castTo(node, type) }
        }
    }

    override fun equals(other: Any?): Boolean {
        if (this === other) return true
        if (other == null || javaClass != other.javaClass) return false
        other as JoinTableFilterInfo
        if (columnName != other.columnName) return false
        if (type != other.type) return false
        return values == other.values
    }

    override fun hashCode(): Int {
        var result = columnName.hashCode()
        result = 31 * result + type.hashCode()
        result = 31 * result + values.hashCode()
        return result
    }

    override fun toString(): String =
        "JoinTableFilterInfo{" +
            "columnName='$columnName', " +
            "type=$type, " +
            "values=$values" +
            "}"

    open fun parse(node: Node): Any? = jsonNodeValueGetter.apply(node)

    companion object {

        @JvmStatic
        fun of(prop: ImmutableProp): JoinTableFilterInfo? {
            var currentProp = prop
            val mappedBy = currentProp.mappedBy
            if (mappedBy != null) {
                currentProp = mappedBy
            }
            val joinTable = currentProp.getAnnotation(JoinTable::class.java) ?: return null
            val filter = joinTable.filter ?: return null
            if (filter.columnName == "<illegal-column-name>") {
                return null
            }
            if (filter.columnName.isEmpty()) {
                throw ModelException(
                    "Illegal property \"" +
                        currentProp +
                        "\", the argument \"columnName\" of \"@" +
                        JoinTable.JoinTableFilter::class.java.name +
                        "\" cannot be empty string"
                )
            }
            val type: Class<*> = filter.type.java
            if (!type.isPrimitive && type != String::class.java) {
                if (type != String::class.java || filter.values.isNotEmpty()) {
                    throw ModelException(
                        "Illegal property \"" +
                            currentProp +
                            "\", the argument \"type\" of \"@" +
                            JoinTable.JoinTableFilter::class.java.name +
                            "\" must be primitive type of string"
                    )
                }
            }
            val values = filter.values
            if (values.isEmpty()) {
                throw ModelException(
                    "Illegal property \"" +
                        currentProp +
                        "\", the argument \"values\" of \"@" +
                        JoinTable.JoinTableFilter::class.java.name +
                        "\" cannot be default value"
                )
            }
            val parsedValues = TreeSet<Any>()
            for (value in values) {
                val parsedValue = parseValue(value, type, currentProp)
                if (!parsedValues.add(parsedValue)) {
                    throw ModelException(
                        "Illegal property \"" +
                            currentProp +
                            "\", the elements of the argument \"values\" of \"@" +
                            JoinTable.JoinTableFilter::class.java.name +
                            "\" are not unique, the duplicated value is \"" +
                            parsedValue +
                            "\""
                    )
                }
            }
            return JoinTableFilterInfo(
                filter.columnName,
                type,
                Collections.unmodifiableList(ArrayList(parsedValues))
            )
        }

        private fun parseValue(value: String, type: Class<*>, prop: ImmutableProp): Any {
            if (value == "null") {
                throw ModelException(
                    "Illegal property \"" +
                        prop +
                        "\", the argument \"values\" of \"@" +
                        JoinTable.JoinTableFilter::class.java.name +
                        "\" cannot contains \"null\""
                )
            }
            if (type == String::class.java) {
                return value
            }
            if (type == Boolean::class.java) {
                return java.lang.Boolean.parseBoolean(value)
            }
            if (type == Char::class.java) {
                if (value.length != 1) {
                    throw ModelException(
                        "Illegal property \"" +
                            prop +
                            "\", the argument \"values\" of \"@" +
                            JoinTable.JoinTableFilter::class.java.name +
                            "\" cannot contains \"" +
                            value +
                            "\" because its type is char"
                    )
                }
                return value
            }
            try {
                if (type == Byte::class.java) {
                    return java.lang.Byte.parseByte(value)
                }
                if (type == Short::class.java) {
                    return java.lang.Short.parseShort(value)
                }
                if (type == Int::class.java) {
                    return Integer.parseInt(value)
                }
                if (type == Long::class.java) {
                    return java.lang.Long.parseLong(value)
                }
                if (type == Float::class.java) {
                    return java.lang.Float.parseFloat(value)
                }
                if (type == Double::class.java) {
                    return java.lang.Double.parseDouble(value)
                }
            } catch (ex: NumberFormatException) {
                throw ModelException(
                    "Illegal property \"" +
                        prop +
                        "\", the argument \"values\" of \"@" +
                        JoinTable.JoinTableFilter::class.java.name +
                        "\" cannot contains \"" +
                        value +
                        "\" which cannot be parsed to \"" +
                        type.name +
                        "\""
                )
            }
            throw AssertionError("Internal bug: Illegal filtered column type")
        }

        private fun castToBoolean(node: Node): Boolean {
            val text = node.castTo(String::class.java)
            if ("true" == text || "yes" == text) {
                return true
            }
            return node.castTo(Int::class.java) != 0
        }

        @Suppress("UNCHECKED_CAST")
        private fun castTo(node: Node, type: Class<*>): Any? =
            node.castTo(type as Class<Any?>)
    }
}
