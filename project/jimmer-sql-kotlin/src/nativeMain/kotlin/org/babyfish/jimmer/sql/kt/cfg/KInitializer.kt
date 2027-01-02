package org.babyfish.jimmer.sql.kt.cfg

import org.babyfish.jimmer.sql.kt.KSqlClient

fun interface KInitializer {
    fun initialize(client: KSqlClient)
}
