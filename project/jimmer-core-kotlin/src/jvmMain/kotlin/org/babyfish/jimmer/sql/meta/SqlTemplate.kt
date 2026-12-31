package org.babyfish.jimmer.sql.meta

import java.util.ArrayList
import java.util.HashMap
import java.util.Objects
import java.util.function.Function

abstract class SqlTemplate protected constructor(
    @JvmField val parts: List<@JvmSuppressWildcards Any>
) {

    private val charCount: Int = parts.sumOf { if (it is String) it.length else 0 }

    private val placeholderCountMap: Map<Placeholder, Int>

    init {
        val map = HashMap<Placeholder, Int>()
        for (o in parts) {
            if (o is Placeholder) {
                val count = map[o]
                map[o] = if (count != null) count + 1 else 1
            }
        }
        placeholderCountMap = map
    }

    open fun toSql(placeHolderValues: Map<Placeholder, @JvmSuppressWildcards String?>): String {
        var capacity = charCount
        for ((placeholder, count) in placeholderCountMap) {
            val value = placeHolderValues[placeholder]
            if (value == null || value.isEmpty()) {
                throw IllegalArgumentException(
                    "The value of placeholder \"%${placeholder}\" is not specified"
                )
            }
            capacity += value.length * count
        }
        val builder = StringBuilder(capacity)
        for (part in parts) {
            if (part is String) {
                builder.append(part)
            } else {
                builder.append(placeHolderValues[part as Placeholder])
            }
        }
        return builder.toString()
    }

    override fun equals(other: Any?): Boolean {
        if (this === other) return true
        if (other == null || javaClass != other.javaClass) return false
        other as SqlTemplate
        return charCount == other.charCount &&
            parts == other.parts &&
            placeholderCountMap == other.placeholderCountMap
    }

    override fun hashCode(): Int =
        Objects.hash(parts, charCount, placeholderCountMap)

    open class Placeholder(
        @JvmField val name: String
    ) {

        override fun equals(other: Any?): Boolean {
            if (this === other) return true
            if (other !is Placeholder) return false
            return name == other.name
        }

        override fun hashCode(): Int = Objects.hash(name)

        override fun toString(): String = "PlaceHolder{name='$name'}"
    }

    companion object {

        @JvmStatic
        protected fun <T : SqlTemplate> create(
            sql: String,
            placeholders: Collection<@JvmSuppressWildcards Placeholder>,
            constructor: Function<List<@JvmSuppressWildcards Any>, T>
        ): T {
            if (sql.isEmpty()) {
                throw IllegalArgumentException("Empty sql")
            }
            val parts = ArrayList<Any>()
            var partBuilder = StringBuilder()
            var inStr = false
            var parenthesesDepth = 0
            val size = sql.length
            var i = 0
            while (i < size) {
                val c = sql[i]
                if (c == '\'') {
                    inStr = !inStr
                }
                if (inStr) {
                    partBuilder.append(c)
                    i++
                    continue
                }
                var foundPlaceHolder = false
                if (c == '%') {
                    for (placeHolder in placeholders) {
                        val holderLen = placeHolder.name.length
                        if (i + holderLen + 1 <= size) {
                            val expectedEnd: Boolean
                            if (i + holderLen + 1 < size) {
                                val end = sql[i + holderLen + 1]
                                expectedEnd = end != '_' && end != '$' &&
                                    !Character.isLetter(end) && !Character.isDigit(c)
                            } else {
                                expectedEnd = true
                            }
                            if (expectedEnd) {
                                val word = sql.substring(i + 1, i + holderLen + 1)
                                if (word == placeHolder.name) {
                                    val part = partBuilder.toString()
                                    if (part.isNotEmpty()) {
                                        parts.add(part)
                                        partBuilder = StringBuilder()
                                    }
                                    parts.add(placeHolder)
                                    i += holderLen
                                    foundPlaceHolder = true
                                    break
                                }
                            }
                        }
                    }
                }
                if (!foundPlaceHolder) {
                    when (c) {
                        '(' -> parenthesesDepth++
                        ')' -> parenthesesDepth--
                        ',' -> if (parenthesesDepth == 0) {
                            throw IllegalArgumentException(
                                "Unexpected character '$c' the formula sql \"$sql\""
                            )
                        }
                    }
                    partBuilder.append(c)
                }
                i++
            }
            val part = partBuilder.toString()
            if (part.isNotEmpty()) {
                parts.add(part)
            }
            val template = constructor.apply(parts)
            val sqlTemplate: SqlTemplate = template
            for (placeholder in placeholders) {
                if (!sqlTemplate.placeholderCountMap.containsKey(placeholder)) {
                    throw IllegalArgumentException(
                        "The placeholder \"%${placeholder.name}\" is missing"
                    )
                }
            }
            return template
        }
    }
}
