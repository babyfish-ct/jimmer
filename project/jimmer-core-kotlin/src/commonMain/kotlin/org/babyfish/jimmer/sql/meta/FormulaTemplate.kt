package org.babyfish.jimmer.sql.meta


open class FormulaTemplate private constructor(
    parts: List<Any>
) : SqlTemplate(parts) {

    open fun toSql(alias: String?): String =
        toSql(mapOf(PLACEHOLDER to alias))

    companion object {

        private val PLACEHOLDER = Placeholder("alias")

        fun of(sql: String): FormulaTemplate =
            create(sql, listOf(PLACEHOLDER)) { parts ->
                FormulaTemplate(parts)
            }
    }
}
