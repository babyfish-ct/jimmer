package org.babyfish.jimmer.sql.db.k8c

import cn.enaium.k8c.api.SqlType
import kotlin.uuid.Uuid

internal object K8cMySqlAdapter : K8cAdapter {

    override fun adaptBinding(value: Any?, sqlType: SqlType?): Pair<Any?, SqlType?> =
        if (value is Uuid) {
            value.toByteArray() to SqlType.BINARY
        } else {
            value to sqlType
        }

    override fun normalizeAffectedRowCount(sql: String, rowsUpdated: Long): Long =
        if (rowsUpdated == 2L && sql.contains("on duplicate key update", ignoreCase = true)) {
            1L
        } else {
            rowsUpdated
        }
}
