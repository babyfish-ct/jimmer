package org.babyfish.jimmer.sql.db.k8c

internal object K8cPostgresAdapter : K8cAdapter {
    override fun rewriteSql(sql: String): String =
        rewriteQuestionMarkPlaceholders(sql)
}
