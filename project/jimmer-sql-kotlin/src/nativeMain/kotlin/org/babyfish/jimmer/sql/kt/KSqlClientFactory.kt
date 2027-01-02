package org.babyfish.jimmer.sql.kt

import org.babyfish.jimmer.sql.SqlClient
import org.babyfish.jimmer.sql.NativeSqlClientImpl
import org.babyfish.jimmer.sql.kt.cfg.KSqlClientDsl
import org.babyfish.jimmer.sql.kt.cfg.newKSqlClient as buildNewKSqlClient
import org.babyfish.jimmer.sql.kt.impl.NativeKSqlClientImpl
import org.babyfish.jimmer.sql.kt.impl.NativeRuntime

fun newKSqlClient(block: KSqlClientDsl.() -> Unit): KSqlClient =
    buildNewKSqlClient(block)

fun SqlClient.toKSqlClient(): KSqlClient {
    val impl = this as? NativeSqlClientImpl
        ?: throw IllegalArgumentException(
            "SqlClient must be an instance of NativeSqlClientImpl on Kotlin/Native"
        )
    return NativeKSqlClientImpl(impl, NativeRuntime(impl.configuration))
}
