package org.babyfish.jimmer.sql.db.k8c

internal object K8cSqliteAdapter : K8cAdapter {

    override fun rewriteSql(sql: String): String = rewriteSqliteSql(sql)
}

private fun rewriteSqliteSql(sql: String): String {
    var result = sql
    if (result.contains("any(", ignoreCase = true) ||
        result.contains("all(", ignoreCase = true) ||
        result.contains("some(", ignoreCase = true)
    ) {
        result = replaceSqlTextIgnoreCase(result, "= any(", "in (")
        result = replaceSqlTextIgnoreCase(result, "= some(", "in (")
        result = replaceSqlTextIgnoreCase(result, "<> all(", "not in (")
    }
    result = rewriteSqliteSetOperators(result)
    return rewriteSqliteExistsCompound(result)
}

private fun rewriteSqliteSetOperators(sql: String): String {
    if (!sql.contains("minus", ignoreCase = true)) return sql
    val builder = StringBuilder(sql.length)
    var index = 0
    var quote: Char? = null
    while (index < sql.length) {
        val ch = sql[index]
        if (quote != null) {
            builder.append(ch)
            if (ch == quote) {
                if (quote == '\'' && index + 1 < sql.length && sql[index + 1] == '\'') {
                    builder.append(sql[index + 1])
                    index += 2
                    continue
                }
                quote = null
            }
            index++
            continue
        }
        if (ch == '\'' || ch == '"' || ch == '`') {
            quote = ch
            builder.append(ch)
            index++
            continue
        }
        if (ch.isLetter()) {
            var end = index + 1
            while (end < sql.length && (sql[end].isLetterOrDigit() || sql[end] == '_')) {
                end++
            }
            val word = sql.substring(index, end)
            if (word.equals("minus", ignoreCase = true)) {
                builder.append("except")
            } else {
                builder.append(word)
            }
            index = end
            continue
        }
        builder.append(ch)
        index++
    }
    return builder.toString()
}

private fun rewriteSqliteExistsCompound(sql: String): String {
    if (!sql.contains("exists", ignoreCase = true)) return sql
    var result = sql
    var search = 0
    while (true) {
        val existsIndex = result.indexOf("exists", search, ignoreCase = true)
        if (existsIndex < 0) return result
        var cursor = existsIndex + 6
        while (cursor < result.length && result[cursor].isWhitespace()) cursor++
        if (cursor >= result.length || result[cursor] != '(') {
            search = existsIndex + 6
            continue
        }
        val existsOpen = cursor
        cursor++
        while (cursor < result.length && result[cursor].isWhitespace()) cursor++
        if (cursor >= result.length || result[cursor] != '(') {
            search = existsOpen + 1
            continue
        }
        val leftOpen = cursor
        val leftClose = findMatchingParen(result, leftOpen)
        if (leftClose < 0) {
            search = leftOpen + 1
            continue
        }
        cursor = leftClose + 1
        while (cursor < result.length && result[cursor].isWhitespace()) cursor++
        val opStart = cursor
        while (cursor < result.length && result[cursor].isLetter()) cursor++
        var operator = result.substring(opStart, cursor).lowercase()
        if (operator.isEmpty()) {
            search = existsOpen + 1
            continue
        }
        val afterFirstWord = cursor
        while (cursor < result.length && result[cursor].isWhitespace()) cursor++
        if (cursor + 3 <= result.length &&
            result.regionMatches(cursor, "all", 0, 3, ignoreCase = true) &&
            (cursor + 3 >= result.length || !result[cursor + 3].isLetter())
        ) {
            operator += " all"
            cursor += 3
            while (cursor < result.length && result[cursor].isWhitespace()) cursor++
        } else if (cursor == afterFirstWord) {
            while (cursor < result.length && result[cursor].isWhitespace()) cursor++
        }
        if (cursor >= result.length || result[cursor] != '(') {
            search = existsOpen + 1
            continue
        }
        val rightOpen = cursor
        val rightClose = findMatchingParen(result, rightOpen)
        if (rightClose < 0) {
            search = rightOpen + 1
            continue
        }
        cursor = rightClose + 1
        while (cursor < result.length && result[cursor].isWhitespace()) cursor++
        if (cursor >= result.length || result[cursor] != ')') {
            search = existsOpen + 1
            continue
        }
        val existsClose = cursor
        val sqliteOperator = when (operator) {
            "minus" -> "except"
            "minus all" -> "except all"
            "union", "union all", "intersect", "except", "except all" -> operator
            else -> {
                search = existsOpen + 1
                continue
            }
        }
        val left = result.substring(leftOpen + 1, leftClose)
        val right = result.substring(rightOpen + 1, rightClose)
        val replacement = buildString {
            append("exists(")
            append(rewriteSqliteExistsCompound(left))
            append(' ')
            append(sqliteOperator)
            append(' ')
            append(rewriteSqliteExistsCompound(right))
            append(')')
        }
        result = result.substring(0, existsIndex) + replacement + result.substring(existsClose + 1)
        search = existsIndex + 1
    }
}

private fun findMatchingParen(text: String, openIndex: Int): Int {
    var depth = 0
    var index = openIndex
    var inString = false
    while (index < text.length) {
        val ch = text[index]
        if (inString) {
            if (ch == '\'') {
                if (index + 1 < text.length && text[index + 1] == '\'') {
                    index += 2
                    continue
                }
                inString = false
            }
        } else {
            when (ch) {
                '\'' -> inString = true
                '(' -> depth++
                ')' -> {
                    depth--
                    if (depth == 0) return index
                }
            }
        }
        index++
    }
    return -1
}
