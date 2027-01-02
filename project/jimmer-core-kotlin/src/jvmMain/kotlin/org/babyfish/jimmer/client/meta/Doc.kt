package org.babyfish.jimmer.client.meta

import java.io.BufferedReader
import java.io.IOException
import java.io.StringReader
import java.util.Collections
import java.util.LinkedHashMap

@Suppress("UNCHECKED_CAST")
private fun <T> unsafeNull(): T = null as T

@Suppress("UNCHECKED_CAST")
open class Doc(
    value: String?,
    parameterValueMap: Map<String, String?>?,
    returnValue: String?,
    propertyValueMap: Map<String, String?>?
) {

    open val value: String? = value

    open val parameterValueMap: Map<String, String?> =
        if (parameterValueMap == null || parameterValueMap.isEmpty()) {
            Collections.emptyMap()
        } else {
            Collections.unmodifiableMap(parameterValueMap as MutableMap<String, String?>)
        }

    open val returnValue: String? = returnValue

    open val propertyValueMap: Map<String, String?> =
        if (propertyValueMap == null || propertyValueMap.isEmpty()) {
            Collections.emptyMap()
        } else {
            Collections.unmodifiableMap(propertyValueMap as MutableMap<String, String?>)
        }

    private var cachedToString: String? = null

    override fun toString(): String {
        var str = cachedToString
        if (str == null) {
            str = toStringImpl()
            cachedToString = str
        }
        return str
    }

    private fun toStringImpl(): String {
        val builder = StringBuilder()
        if (value != null) {
            builder.append(value).append('\n')
        }
        for (e in parameterValueMap.entries) {
            builder.append("@param ").append(e.key).append(' ').append(e.value).append('\n')
        }
        for (e in propertyValueMap.entries) {
            builder.append("@property ").append(e.key).append(' ').append(e.value).append('\n')
        }
        if (returnValue != null) {
            builder.append("@return ").append(returnValue).append('\n')
        }
        return builder.toString()
    }

    companion object {

        @JvmStatic
        fun parse(doc: String?): Doc {
            var text = doc
            if (text != null) {
                text = text.trim { it <= ' ' } // KSP does not trim the documentation
            }
            if (text == null || text.isEmpty()) {
                return unsafeNull()
            }

            val builder = Builder()
            try {
                BufferedReader(StringReader(text)).use { reader ->
                    while (true) {
                        val line = reader.readLine() ?: break
                        val start = indexOfNonWhiteSpace(line, 0)
                        if (start == -1) {
                            builder.append(line)
                            continue
                        }
                        if (line.startsWith("@param", start) &&
                            line.length > 6 &&
                            Character.isWhitespace(line[start + 6])
                        ) {
                            val begin = indexOfNonWhiteSpace(line, start + 6)
                            if (begin != -1) {
                                val end = indexOfWhiteSpace(line, begin + 1)
                                if (end == -1) {
                                    builder.switchToParam(line.substring(begin))
                                } else {
                                    builder.switchToParam(line.substring(begin, end))
                                    val rest = indexOfNonWhiteSpace(line, end)
                                    if (rest != -1) {
                                        builder.append(line.substring(rest))
                                    } else {
                                        builder.append(line.substring(end))
                                    }
                                }
                            } else {
                                val rest = indexOfNonWhiteSpace(line, start + 6)
                                if (rest != -1) {
                                    builder.append(line.substring(rest))
                                } else {
                                    builder.append(line.substring(start + 6))
                                }
                            }
                        } else if (line.startsWith("@property", start) &&
                            line.length > 9 &&
                            Character.isWhitespace(line[start + 9])
                        ) {
                            val begin = indexOfNonWhiteSpace(line, start + 9)
                            if (begin != -1) {
                                val end = indexOfWhiteSpace(line, begin + 1)
                                if (end == -1) {
                                    builder.switchToProperty(line.substring(begin))
                                } else {
                                    builder.switchToProperty(line.substring(begin, end))
                                    val rest = indexOfNonWhiteSpace(line, end)
                                    if (rest != -1) {
                                        builder.append(line.substring(rest))
                                    } else {
                                        builder.append(line.substring(end))
                                    }
                                }
                            } else {
                                builder.append(line.substring(start + 9))
                            }
                        } else if (line.startsWith("@return", start)) {
                            val begin = indexOfNonWhiteSpace(line, start + 7)
                            builder.switchToReturn()
                            if (begin != -1) {
                                builder.append(line.substring(begin))
                            } else {
                                builder.append(line.substring(start + 7))
                            }
                        } else if (line.startsWith("@", start)) {
                            builder.switchToIgnored()
                        } else {
                            if (line[0] <= ' ') {
                                builder.append(line.substring(1))
                            } else {
                                builder.append(line)
                            }
                        }
                    }
                }
            } catch (ex: IOException) {
                throw AssertionError("Cannot parse documentation comment")
            }
            return builder.build()
        }

        @JvmStatic
        fun valueOf(doc: Doc?): String? = doc?.value

        @JvmStatic
        fun returnOf(doc: Doc?): String? = doc?.returnValue

        @JvmStatic
        fun paramOf(doc: Doc?, param: String?): String? = doc?.parameterValueMap?.get(param)

        @JvmStatic
        fun propertyOf(doc: Doc?, property: String?): String? = doc?.propertyValueMap?.get(property)

        private fun indexOfNonWhiteSpace(line: String, start: Int): Int {
            val size = line.length
            for (i in start until size) {
                if (line[i] > ' ') {
                    return i
                }
            }
            return -1
        }

        private fun indexOfWhiteSpace(line: String, start: Int): Int {
            val size = line.length
            for (i in start until size) {
                if (line[i] <= ' ') {
                    return i
                }
            }
            return -1
        }
    }

    private class Builder {

        private var value: String? = null

        private val parameterValueMap = LinkedHashMap<String, String?>()

        private val propertyValueMap = LinkedHashMap<String, String?>()

        private var returnValue: String? = null

        private var currentParamName: String? = null

        private var currentPropertyName: String? = null

        private var currentReturn: Boolean = false

        private var currentIgnored: Boolean = false

        private var sb = StringBuilder()

        fun switchToParam(name: String?) {
            commit()
            currentParamName = name ?: "<unknown>"
        }

        fun switchToProperty(name: String?) {
            commit()
            currentPropertyName = name ?: "<unknown>"
        }

        fun switchToReturn() {
            commit()
            currentReturn = true
        }

        fun switchToIgnored() {
            commit()
            currentIgnored = true
        }

        fun append(text: String) {
            if (!currentIgnored) {
                sb.append(text).append('\n')
            }
        }

        fun build(): Doc {
            commit()
            return Doc(
                if (value != null && !value!!.isEmpty()) value else null,
                parameterValueMap,
                if (returnValue != null && !returnValue!!.isEmpty()) returnValue else null,
                propertyValueMap
            )
        }

        private fun commit() {
            if (sb.isNotEmpty() && sb[sb.length - 1] == '\n') {
                sb.setLength(sb.length - 1)
            }
            when {
                currentParamName != null -> {
                    parameterValueMap[currentParamName!!] = sb.toString()
                    currentParamName = null
                }
                currentPropertyName != null -> {
                    propertyValueMap[currentPropertyName!!] = sb.toString()
                    currentPropertyName = null
                }
                currentReturn -> {
                    returnValue = sb.toString()
                    currentReturn = false
                }
                !currentIgnored -> value = sb.toString()
            }
            sb = StringBuilder()
        }
    }
}
