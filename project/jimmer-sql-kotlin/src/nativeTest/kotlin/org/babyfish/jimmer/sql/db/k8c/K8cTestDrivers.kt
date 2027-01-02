package org.babyfish.jimmer.sql.db.k8c

import cn.enaium.k8c.mariadb.MariadbConnectionFactoryProvider
import cn.enaium.k8c.mysql.MysqlConnectionFactoryProvider
import cn.enaium.k8c.postgresql.PostgresqlConnectionFactoryProvider
import cn.enaium.k8c.sqlite.SQLiteConnectionFactoryProvider

private var k8cTestDriversRegistered: Boolean = false

fun registerK8cTestDrivers() {
    if (k8cTestDriversRegistered) return
    k8cTestDriversRegistered = true
    SQLiteConnectionFactoryProvider.register()
    PostgresqlConnectionFactoryProvider.register()
    MysqlConnectionFactoryProvider.register()
    MariadbConnectionFactoryProvider.register()
}

fun k8cTestConnectionProvider(url: String): K8cConnectionProvider {
    registerK8cTestDrivers()
    return k8cConnectionProvider(url)
}
