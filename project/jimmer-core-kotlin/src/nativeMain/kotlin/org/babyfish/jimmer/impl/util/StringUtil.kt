package org.babyfish.jimmer.impl.util

actual object StringUtil {

    actual enum class SnakeCase {
        ORIGINAL,
        LOWER,
        UPPER
    }

    actual fun identifier(vararg parts: String): String {
        val builder = StringBuilder()
        var prevPartEndsWithLower = false
        for (part in parts) {
            if (part.isEmpty()) continue
            if (prevPartEndsWithLower) {
                if (part[0].isUpperCase()) {
                    builder.append(part)
                } else {
                    builder.append(part[0].uppercaseChar()).append(part.substring(1))
                }
            } else {
                if (part[0].isLowerCase()) {
                    builder.append(part)
                } else {
                    val arr = part.toCharArray()
                    for (i in arr.indices) {
                        if (arr[i].isLowerCase()) break
                        arr[i] = arr[i].lowercaseChar()
                    }
                    builder.append(arr)
                }
            }
            prevPartEndsWithLower = part[part.length - 1].isLowerCase()
        }
        return builder.toString()
    }

    actual fun typeName(vararg parts: String): String {
        val builder = StringBuilder()
        var prevPartEndsWithLower = true
        for (part in parts) {
            if (part.isEmpty()) continue
            if (prevPartEndsWithLower) {
                if (part[0].isUpperCase()) {
                    builder.append(part)
                } else {
                    builder.append(part[0].uppercaseChar()).append(part.substring(1))
                }
            } else {
                if (part[0].isLowerCase()) {
                    builder.append(part)
                } else {
                    val arr = part.toCharArray()
                    for (i in arr.indices) {
                        if (arr[i].isLowerCase()) break
                        arr[i] = arr[i].lowercaseChar()
                    }
                    builder.append(arr)
                }
            }
            prevPartEndsWithLower = part[part.length - 1].isLowerCase()
        }
        return builder.toString()
    }

    actual fun snake(text: String, snakeCase: SnakeCase): String {
        val builder = StringBuilder()
        var isPrevLowerCase = false
        for (c in text) {
            val isLowerCase = c.isLowerCase() || c.isDigit()
            if (isPrevLowerCase && !isLowerCase) builder.append('_')
            isPrevLowerCase = isLowerCase
            when (snakeCase) {
                SnakeCase.UPPER -> builder.append(c.uppercaseChar())
                SnakeCase.LOWER -> builder.append(c.lowercaseChar())
                else -> builder.append(c)
            }
        }
        return builder.toString()
    }

    actual fun propName(method: String, isBoolean: Boolean): String? {
        if (method.length > 3 && !method[3].isLowerCase() && method.startsWith("get")) {
            return identifier(method.substring(3))
        }
        if (isBoolean && method.length > 2 && method.startsWith("is") && !method[2].isLowerCase()) {
            return identifier(method.substring(2))
        }
        return null
    }

    actual fun removeSuffixes(value: String, vararg suffixes: String?): String? {
        val sorted = suffixes.sortedByDescending { it?.length ?: 0 }
        for (suffix in sorted) {
            if (suffix != null && suffix.isNotEmpty() && value.endsWith(suffix)) {
                return value.substring(0, value.length - suffix.length)
            }
        }
        return null
    }
}
