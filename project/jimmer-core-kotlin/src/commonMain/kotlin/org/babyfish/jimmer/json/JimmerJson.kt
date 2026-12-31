package org.babyfish.jimmer.json

import kotlinx.datetime.LocalDate
import kotlinx.datetime.LocalDateTime
import kotlinx.datetime.LocalTime

/**
 * A KMP-friendly structural JSON value.
 *
 * Immutable model types can implement this interface and expose an ordered
 * view of their loaded properties without depending on JVM reflection.
 */
interface JsonSerializable {
    fun toJsonValue(): Any?
}

/** Minimal, dependency-free JSON serialization for KMP immutable structures. */
object JimmerJson {

    fun serializeJson(value: Any?): String {
        val out = StringBuilder()
        write(out, value)
        return out.toString()
    }

    fun parseJson(text: String): Any? {
        val parser = Parser(text)
        val value = parser.parseValue()
        parser.skipWhitespace()
        require(parser.isEnd()) { "Unexpected trailing JSON content at ${parser.position}" }
        return value
    }

    private fun write(out: StringBuilder, value: Any?) {
        when (value) {
            null -> out.append("null")
            is Boolean -> out.append(value)
            is Byte -> out.append(value)
            is Short -> out.append(value)
            is Int -> out.append(value)
            is Long -> out.append(value)
            is Float -> {
                require(value.isFinite()) { "Non-finite floating-point value cannot be serialized as JSON" }
                out.append(value)
            }
            is Double -> {
                require(value.isFinite()) { "Non-finite floating-point value cannot be serialized as JSON" }
                out.append(value)
            }
            is Char -> writeString(out, value.toString())
            is CharSequence -> writeString(out, value.toString())
            is LocalDate -> writeString(out, value.toString())
            is LocalTime -> writeString(out, formatLocalTime(value))
            is LocalDateTime -> writeString(
                out,
                value.date.toString() + " " + formatLocalTime(value.time)
            )
            is Enum<*> -> writeString(out, value.name)
            is JsonSerializable -> {
                val normalized = value.toJsonValue()
                require(normalized !== value) { "JsonSerializable.toJsonValue() cannot return itself" }
                write(out, normalized)
            }
            is Map<*, *> -> {
                out.append('{')
                var first = true
                for ((key, item) in value) {
                    require(key != null) { "JSON object key cannot be null" }
                    if (!first) out.append(',')
                    first = false
                    writeString(out, key.toString())
                    out.append(':')
                    write(out, item)
                }
                out.append('}')
            }
            is Iterable<*> -> {
                out.append('[')
                var first = true
                for (item in value) {
                    if (!first) out.append(',')
                    first = false
                    write(out, item)
                }
                out.append(']')
            }
            is BooleanArray -> writeArray(out, value)
            is ByteArray -> writeArray(out, value)
            is ShortArray -> writeArray(out, value)
            is IntArray -> writeArray(out, value)
            is LongArray -> writeArray(out, value)
            is FloatArray -> writeArray(out, value)
            is DoubleArray -> writeArray(out, value)
            is CharArray -> writeArray(out, value)
            is Array<*> -> writeArray(out, value.asIterable())
            else -> throw IllegalArgumentException(
                "Cannot serialize ${value::class.simpleName} as JSON"
            )
        }
    }

    private fun writeArray(out: StringBuilder, values: BooleanArray) {
        out.append('[')
        values.forEachIndexed { index, value ->
            if (index > 0) out.append(',')
            out.append(value)
        }
        out.append(']')
    }

    private fun writeArray(out: StringBuilder, values: ByteArray) {
        out.append('[')
        values.forEachIndexed { index, value ->
            if (index > 0) out.append(',')
            out.append(value)
        }
        out.append(']')
    }

    private fun writeArray(out: StringBuilder, values: ShortArray) {
        out.append('[')
        values.forEachIndexed { index, value ->
            if (index > 0) out.append(',')
            out.append(value)
        }
        out.append(']')
    }

    private fun writeArray(out: StringBuilder, values: IntArray) {
        out.append('[')
        values.forEachIndexed { index, value ->
            if (index > 0) out.append(',')
            out.append(value)
        }
        out.append(']')
    }

    private fun writeArray(out: StringBuilder, values: LongArray) {
        out.append('[')
        values.forEachIndexed { index, value ->
            if (index > 0) out.append(',')
            out.append(value)
        }
        out.append(']')
    }

    private fun writeArray(out: StringBuilder, values: FloatArray) {
        out.append('[')
        values.forEachIndexed { index, value ->
            if (index > 0) out.append(',')
            require(value.isFinite()) { "Non-finite floating-point value cannot be serialized as JSON" }
            out.append(value)
        }
        out.append(']')
    }

    private fun writeArray(out: StringBuilder, values: DoubleArray) {
        out.append('[')
        values.forEachIndexed { index, value ->
            if (index > 0) out.append(',')
            require(value.isFinite()) { "Non-finite floating-point value cannot be serialized as JSON" }
            out.append(value)
        }
        out.append(']')
    }

    private fun writeArray(out: StringBuilder, values: CharArray) {
        out.append('[')
        values.forEachIndexed { index, value ->
            if (index > 0) out.append(',')
            writeString(out, value.toString())
        }
        out.append(']')
    }

    private fun writeArray(out: StringBuilder, values: Iterable<*>) {
        out.append('[')
        var first = true
        for (value in values) {
            if (!first) out.append(',')
            first = false
            write(out, value)
        }
        out.append(']')
    }

    private fun formatLocalTime(value: LocalTime): String {
        val base = value.hour.toString().padStart(2, '0') + ":" +
            value.minute.toString().padStart(2, '0') + ":" +
            value.second.toString().padStart(2, '0')
        if (value.nanosecond == 0) return base
        val fraction = value.nanosecond.toString().padStart(9, '0').trimEnd('0')
        return "$base.$fraction"
    }

    private fun writeString(out: StringBuilder, value: String) {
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
                else -> {
                    if (ch < ' ') {
                        out.append("\\u")
                        val code = ch.code
                        out.append(HEX[code shr 12 and 0xF])
                        out.append(HEX[code shr 8 and 0xF])
                        out.append(HEX[code shr 4 and 0xF])
                        out.append(HEX[code and 0xF])
                    } else {
                        out.append(ch)
                    }
                }
            }
        }
        out.append('"')
    }

    private const val HEX = "0123456789abcdef"
}

private class Parser(private val text: String) {
    var position: Int = 0
        private set

    fun isEnd(): Boolean = position >= text.length

    fun skipWhitespace() {
        while (!isEnd() && text[position].isWhitespace()) position++
    }

    fun parseValue(): Any? {
        skipWhitespace()
        require(!isEnd()) { "Unexpected end of JSON at $position" }
        return when (val ch = text[position]) {
            '{' -> parseObject()
            '[' -> parseArray()
            '"' -> parseString()
            't' -> parseLiteral("true", true)
            'f' -> parseLiteral("false", false)
            'n' -> parseLiteral("null", null)
            '-', in '0'..'9' -> parseNumber()
            else -> throw IllegalArgumentException("Unexpected JSON character '$ch' at $position")
        }
    }

    private fun parseObject(): Map<String, Any?> {
        expect('{')
        val result = LinkedHashMap<String, Any?>()
        skipWhitespace()
        if (peek('}')) {
            position++
            return result
        }
        while (true) {
            skipWhitespace()
            val key = parseString()
            skipWhitespace()
            expect(':')
            result[key] = parseValue()
            skipWhitespace()
            if (peek('}')) {
                position++
                return result
            }
            expect(',')
        }
    }

    private fun parseArray(): List<Any?> {
        expect('[')
        val result = ArrayList<Any?>()
        skipWhitespace()
        if (peek(']')) {
            position++
            return result
        }
        while (true) {
            result += parseValue()
            skipWhitespace()
            if (peek(']')) {
                position++
                return result
            }
            expect(',')
        }
    }

    private fun parseString(): String {
        expect('"')
        val out = StringBuilder()
        while (!isEnd()) {
            val ch = text[position++]
            when (ch) {
                '"' -> return out.toString()
                '\\' -> {
                    require(!isEnd()) { "Unterminated escape at $position" }
                    when (val escaped = text[position++]) {
                        '"', '\\', '/' -> out.append(escaped)
                        'b' -> out.append('\b')
                        'f' -> out.append('\u000C')
                        'n' -> out.append('\n')
                        'r' -> out.append('\r')
                        't' -> out.append('\t')
                        'u' -> {
                            require(position + 4 <= text.length) { "Invalid unicode escape at $position" }
                            val code = text.substring(position, position + 4).toInt(16)
                            out.append(code.toChar())
                            position += 4
                        }
                        else -> throw IllegalArgumentException("Invalid escape '\\$escaped' at $position")
                    }
                }
                else -> out.append(ch)
            }
        }
        throw IllegalArgumentException("Unterminated JSON string")
    }

    private fun parseNumber(): Number {
        val start = position
        if (peek('-')) position++
        while (!isEnd() && text[position].isDigit()) position++
        var isFloat = false
        if (peek('.')) {
            isFloat = true
            position++
            while (!isEnd() && text[position].isDigit()) position++
        }
        if (peek('e') || peek('E')) {
            isFloat = true
            position++
            if (peek('+') || peek('-')) position++
            while (!isEnd() && text[position].isDigit()) position++
        }
        val token = text.substring(start, position)
        return if (isFloat) {
            token.toDouble()
        } else {
            token.toLongOrNull() ?: token.toDouble()
        }
    }

    private fun parseLiteral(word: String, value: Any?): Any? {
        require(text.startsWith(word, position)) { "Invalid JSON literal at $position" }
        position += word.length
        return value
    }

    private fun expect(ch: Char) {
        skipWhitespace()
        require(!isEnd() && text[position] == ch) { "Expected '$ch' at $position" }
        position++
    }

    private fun peek(ch: Char): Boolean = !isEnd() && text[position] == ch
}

/** Serializes this value using [JimmerJson]. */
fun Any?.toJson(): String = JimmerJson.serializeJson(this)
