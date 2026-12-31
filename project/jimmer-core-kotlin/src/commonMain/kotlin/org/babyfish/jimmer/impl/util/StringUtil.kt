package org.babyfish.jimmer.impl.util

expect object StringUtil {

    fun identifier(vararg parts: String): String

    fun typeName(vararg parts: String): String

    fun snake(text: String, snakeCase: SnakeCase): String

    enum class SnakeCase {
        ORIGINAL,
        LOWER,
        UPPER
    }

    fun propName(method: String, isBoolean: Boolean): String?

    fun removeSuffixes(value: String, vararg suffixes: String?): String?
}
