package org.babyfish.jimmer.sql.db.k8c

/**
 * Shared SQL text rewrites used by database-specific adapters.
 */
internal fun rewriteQuestionMarkPlaceholders(sql: String): String {
    if ('?' !in sql) return sql
    val out = StringBuilder(sql.length + 16)
    var index = 1
    var i = 0
    val n = sql.length
    while (i < n) {
        val c = sql[i]
        when {
            c == '\'' || c == '"' -> {
                val quote = c
                out.append(c)
                i++
                while (i < n) {
                    val ch = sql[i]
                    out.append(ch)
                    i++
                    if (ch == quote) {
                        if (i < n && sql[i] == quote) {
                            out.append(sql[i])
                            i++
                        } else {
                            break
                        }
                    }
                }
            }
            c == '-' && i + 1 < n && sql[i + 1] == '-' -> {
                out.append("--")
                i += 2
                while (i < n) {
                    val ch = sql[i]
                    out.append(ch)
                    i++
                    if (ch == '\n' || ch == '\r') break
                }
            }
            c == '/' && i + 1 < n && sql[i + 1] == '*' -> {
                out.append("/*")
                i += 2
                while (i < n) {
                    if (sql[i] == '*' && i + 1 < n && sql[i + 1] == '/') {
                        out.append("*/")
                        i += 2
                        break
                    }
                    out.append(sql[i])
                    i++
                }
            }
            c == '?' -> {
                out.append('$').append(index++)
                i++
            }
            else -> {
                out.append(c)
                i++
            }
        }
    }
    return out.toString()
}

internal fun replaceSqlTextIgnoreCase(
    text: String,
    needle: String,
    replacement: String
): String {
    val lowerText = text.lowercase()
    val lowerNeedle = needle.lowercase()
    if (!lowerText.contains(lowerNeedle)) return text
    val out = StringBuilder(text.length)
    var offset = 0
    while (true) {
        val index = lowerText.indexOf(lowerNeedle, offset)
        if (index < 0) {
            out.append(text, offset, text.length)
            break
        }
        out.append(text, offset, index)
        out.append(replacement)
        offset = index + needle.length
    }
    return out.toString()
}
