package org.babyfish.jimmer.sql.meta


open class JoinTemplate private constructor(
    parts: List<Any>
) : SqlTemplate(parts) {

    open fun toSql(alias: String?, targetAlias: String?): String {
        return toSql(
            mapOf(
                PLACEHOLDER to alias,
                TARGET_PLACEHOLDER to targetAlias
            )
        )
    }

    companion object {

        private val PLACEHOLDER = Placeholder("alias")

        private val TARGET_PLACEHOLDER = Placeholder("target_alias")

        fun of(sql: String): JoinTemplate =
            create(sql, listOf(PLACEHOLDER, TARGET_PLACEHOLDER)) { parts ->
                JoinTemplate(parts)
            }
    }
}
