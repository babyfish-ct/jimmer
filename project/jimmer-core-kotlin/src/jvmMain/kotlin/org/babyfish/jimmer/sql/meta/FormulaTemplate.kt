package org.babyfish.jimmer.sql.meta

import java.util.Collections

open class FormulaTemplate private constructor(
    parts: List<Any>
) : SqlTemplate(parts) {

    open fun toSql(alias: String?): String =
        toSql(Collections.singletonMap(PLACEHOLDER, alias))

    companion object {

        private val PLACEHOLDER = Placeholder("alias")

        @JvmStatic
        fun of(sql: String): FormulaTemplate =
            create(sql, listOf(PLACEHOLDER)) { parts ->
                FormulaTemplate(parts)
            }
    }
}
