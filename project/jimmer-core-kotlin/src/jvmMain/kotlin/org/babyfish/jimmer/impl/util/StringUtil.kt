package org.babyfish.jimmer.impl.util

actual object StringUtil {

    @JvmStatic
    actual fun identifier(vararg parts: String): String {
        val builder = StringBuilder()
        var prevPartEndsWithLower = false
        for (part in parts) {
            if (part.isEmpty()) {
                continue
            }
            if (prevPartEndsWithLower) {
                if (Character.isUpperCase(part[0])) {
                    builder.append(part)
                } else {
                    builder.append(Character.toUpperCase(part[0])).append(part.substring(1))
                }
            } else {
                if (Character.isLowerCase(part[0])) {
                    builder.append(part)
                } else {
                    val arr = part.toCharArray()
                    for (i in arr.indices) {
                        if (Character.isLowerCase(arr[i])) {
                            break
                        }
                        arr[i] = Character.toLowerCase(arr[i])
                    }
                    builder.append(arr)
                }
            }
            prevPartEndsWithLower = Character.isLowerCase(part[part.length - 1])
        }
        return builder.toString()
    }

    @JvmStatic
    actual fun typeName(vararg parts: String): String {
        val builder = StringBuilder()
        var prevPartEndsWithLower = true
        for (part in parts) {
            if (part.isEmpty()) {
                continue
            }
            if (prevPartEndsWithLower) {
                if (Character.isUpperCase(part[0])) {
                    builder.append(part)
                } else {
                    builder.append(Character.toUpperCase(part[0])).append(part.substring(1))
                }
            } else {
                if (Character.isLowerCase(part[0])) {
                    builder.append(part)
                } else {
                    val arr = part.toCharArray()
                    for (i in arr.indices) {
                        if (Character.isLowerCase(arr[i])) {
                            break
                        }
                        arr[i] = Character.toLowerCase(arr[i])
                    }
                    builder.append(arr)
                }
            }
            prevPartEndsWithLower = Character.isLowerCase(part[part.length - 1])
        }
        return builder.toString()
    }

    @JvmStatic
    actual fun snake(text: String, snakeCase: SnakeCase): String {
        val builder = StringBuilder()
        var isPrevLowerCase = false
        for (c in text) {
            val isLowerCase = Character.isLowerCase(c) || Character.isDigit(c)
            if (isPrevLowerCase && !isLowerCase) {
                builder.append('_')
            }
            isPrevLowerCase = isLowerCase
            when (snakeCase) {
                SnakeCase.UPPER -> builder.append(Character.toUpperCase(c))
                SnakeCase.LOWER -> builder.append(Character.toLowerCase(c))
                else -> builder.append(c)
            }
        }
        return builder.toString()
    }

    actual enum class SnakeCase {
        ORIGINAL,
        LOWER,
        UPPER
    }

    @JvmStatic
    actual fun propName(method: String, isBoolean: Boolean): String? {
        if (method.length > 3 && !Character.isLowerCase(method[3]) && method.startsWith("get")) {
            return identifier(method.substring(3))
        }
        if (isBoolean && method.length > 2 && method.startsWith("is") && !Character.isLowerCase(method[2])) {
            return identifier(method.substring(2))
        }
        return null
    }

    @JvmStatic
    actual fun removeSuffixes(value: String, vararg suffixes: String?): String? {
        suffixes.sortWith { a, b -> b!!.length - a!!.length }
        for (suffix in suffixes) {
            if (suffix != null && suffix.isNotEmpty() && value.endsWith(suffix)) {
                return value.substring(0, value.length - suffix.length)
            }
        }
        return null
    }
}
