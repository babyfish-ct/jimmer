package org.babyfish.jimmer.sql.kt.impl

import kotlin.reflect.KClass

internal fun encodeNativeSerialized(value: Any?): String? {
    if (value == null) return null
    val out = StringBuilder()
    writeSerialized(out, value)
    return out.toString()
}

private fun writeSerialized(out: StringBuilder, value: Any?) {
    when (value) {
        null -> out.append("null")
        is String -> writeJsonString(out, value)
        is Boolean -> out.append(if (value) "true" else "false")
        is Number -> out.append(value.toString())
        is Enum<*> -> writeJsonString(out, value.name)
        is Map<*, *> -> {
            out.append('{')
            var first = true
            for ((k, v) in value) {
                if (!first) out.append(',')
                first = false
                writeJsonString(out, k?.toString() ?: "null")
                out.append(':')
                writeSerialized(out, v)
            }
            out.append('}')
        }
        is Iterable<*> -> {
            out.append('[')
            var first = true
            for (item in value) {
                if (!first) out.append(',')
                first = false
                writeSerialized(out, item)
            }
            out.append(']')
        }
        is Array<*> -> {
            out.append('[')
            value.forEachIndexed { index, item ->
                if (index != 0) out.append(',')
                writeSerialized(out, item)
            }
            out.append(']')
        }
        else -> writeJsonString(out, value.toString())
    }
}

private fun writeJsonString(out: StringBuilder, value: String) {
    out.append('"')
    for (ch in value) {
        when (ch) {
            '"' -> out.append("\\\"")
            '\\' -> out.append("\\\\")
            '\b' -> out.append("\\b")
            '\u000C' -> out.append("\\f")
            '\n' -> out.append("\\n")
            '\r' -> out.append("\\r")
            '\t' -> out.append("\\t")
            else -> if (ch < ' ') {
                out.append("\\u")
                out.append(ch.code.toString(16).padStart(4, '0'))
            } else {
                out.append(ch)
            }
        }
    }
    out.append('"')
}

internal fun decodeNativeSerialized(text: String, element: KClass<*>): Any? {
    val value = SerializedJsonParser(text).parse()
    return when (element.simpleName) {
        "Map", "MutableMap" -> value as? Map<*, *> ?: emptyMap<Any?, Any?>()
        "Set", "MutableSet" -> (value as? List<*>)?.toCollection(LinkedHashSet())
        "List", "MutableList", "Collection", "Iterable" -> value as? List<*> ?: emptyList<Any?>()
        else -> value
    }
}

private class SerializedJsonParser(private val text: String) {
    private var index = 0

    fun parse(): Any? {
        skipWhitespace()
        val result = parseValue()
        skipWhitespace()
        if (index != text.length) {
            throw IllegalArgumentException("Unexpected trailing JSON content at index $index")
        }
        return result
    }

    private fun parseValue(): Any? {
        skipWhitespace()
        if (index >= text.length) throw IllegalArgumentException("Unexpected end of JSON")
        return when (text[index]) {
            '{' -> parseObject()
            '[' -> parseArray()
            '"' -> parseString()
            't' -> parseLiteral("true", true)
            'f' -> parseLiteral("false", false)
            'n' -> parseLiteral("null", null)
            else -> parseNumber()
        }
    }

    private fun parseLiteral(literal: String, value: Any?): Any? {
        if (!text.startsWith(literal, index)) {
            throw IllegalArgumentException("Invalid JSON literal at index $index")
        }
        index += literal.length
        return value
    }

    private fun parseObject(): Map<String, Any?> {
        index++
        val result = LinkedHashMap<String, Any?>()
        skipWhitespace()
        if (index < text.length && text[index] == '}') {
            index++
            return result
        }
        while (true) {
            skipWhitespace()
            if (index >= text.length || text[index] != '"') {
                throw IllegalArgumentException("Expected JSON object key at index $index")
            }
            val key = parseString()
            skipWhitespace()
            if (index >= text.length || text[index] != ':') {
                throw IllegalArgumentException("Expected ':' at index $index")
            }
            index++
            result[key] = parseValue()
            skipWhitespace()
            if (index >= text.length) throw IllegalArgumentException("Unterminated JSON object")
            when (text[index]) {
                ',' -> index++
                '}' -> {
                    index++
                    return result
                }
                else -> throw IllegalArgumentException("Expected ',' or '}' at index $index")
            }
        }
    }

    private fun parseArray(): List<Any?> {
        index++
        val result = ArrayList<Any?>()
        skipWhitespace()
        if (index < text.length && text[index] == ']') {
            index++
            return result
        }
        while (true) {
            result.add(parseValue())
            skipWhitespace()
            if (index >= text.length) throw IllegalArgumentException("Unterminated JSON array")
            when (text[index]) {
                ',' -> index++
                ']' -> {
                    index++
                    return result
                }
                else -> throw IllegalArgumentException("Expected ',' or ']' at index $index")
            }
        }
    }

    private fun parseString(): String {
        index++
        val out = StringBuilder()
        while (index < text.length) {
            val ch = text[index++]
            if (ch == '"') return out.toString()
            if (ch != '\\') {
                out.append(ch)
                continue
            }
            if (index >= text.length) throw IllegalArgumentException("Unterminated JSON escape")
            when (val escaped = text[index++]) {
                '"' -> out.append('"')
                '\\' -> out.append('\\')
                '/' -> out.append('/')
                'b' -> out.append('\b')
                'f' -> out.append('\u000C')
                'n' -> out.append('\n')
                'r' -> out.append('\r')
                't' -> out.append('\t')
                'u' -> {
                    if (index + 4 > text.length) throw IllegalArgumentException("Invalid JSON unicode escape")
                    val hex = text.substring(index, index + 4)
                    out.append(hex.toInt(16).toChar())
                    index += 4
                }
                else -> throw IllegalArgumentException("Invalid JSON escape '\\$escaped'")
            }
        }
        throw IllegalArgumentException("Unterminated JSON string")
    }

    private fun parseNumber(): Any {
        val start = index
        if (index < text.length && (text[index] == '-' || text[index] == '+')) index++
        while (index < text.length && text[index].isDigit()) index++
        var isFloat = false
        if (index < text.length && text[index] == '.') {
            isFloat = true
            index++
            while (index < text.length && text[index].isDigit()) index++
        }
        if (index < text.length && (text[index] == 'e' || text[index] == 'E')) {
            isFloat = true
            index++
            if (index < text.length && (text[index] == '-' || text[index] == '+')) index++
            while (index < text.length && text[index].isDigit()) index++
        }
        if (start == index) throw IllegalArgumentException("Invalid JSON value at index $index")
        val token = text.substring(start, index)
        return if (isFloat) token.toDouble() else token.toLongOrNull() ?: token.toDouble()
    }

    private fun skipWhitespace() {
        while (index < text.length && text[index].isWhitespace()) index++
    }
}
