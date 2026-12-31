package org.babyfish.jimmer.sql.meta

import java.util.HashMap

open class JoinTemplate private constructor(
    parts: List<Any>
) : SqlTemplate(parts) {

    open fun toSql(alias: String?, targetAlias: String?): String {
        val valueMap = HashMap<Placeholder, String?>()
        valueMap[PLACEHOLDER] = alias
        valueMap[TARGET_PLACEHOLDER] = targetAlias
        return toSql(valueMap)
    }

    companion object {

        private val PLACEHOLDER = Placeholder("alias")

        private val TARGET_PLACEHOLDER = Placeholder("target_alias")

        @JvmStatic
        fun of(sql: String): JoinTemplate =
            create(sql, listOf(PLACEHOLDER, TARGET_PLACEHOLDER)) { parts ->
                JoinTemplate(parts)
            }
    }
}
