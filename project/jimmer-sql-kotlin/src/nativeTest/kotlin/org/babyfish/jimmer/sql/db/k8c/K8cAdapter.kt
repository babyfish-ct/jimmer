package org.babyfish.jimmer.sql.db.k8c

import cn.enaium.k8c.api.SqlType

/**
 * Extension point for k8c driver quirks that are outside the generic DB SPI contract.
 *
 * [K8cDbSpi] only talks to this interface; concrete database adaptations live in separate
 * files and are never referenced directly by the generic SPI implementation.
 */
internal interface K8cAdapter {

    fun rewriteSql(sql: String): String = sql

    fun adaptBinding(value: Any?, sqlType: SqlType?): Pair<Any?, SqlType?> =
        value to sqlType

    fun normalizeAffectedRowCount(sql: String, rowsUpdated: Long): Long =
        rowsUpdated
}
