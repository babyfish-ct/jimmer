package org.babyfish.jimmer.sql.db.k8c

import cn.enaium.k8c.api.ConnectionFactory

internal object K8cNoOpAdapter : K8cAdapter

internal fun k8cAdapterFor(factory: ConnectionFactory): K8cAdapter =
    when (factory.getMetadata().name.trim().lowercase()) {
        "postgresql", "postgres" -> K8cPostgresAdapter
        "mysql", "mariadb" -> K8cMySqlAdapter
        "sqlite", "sqlite3" -> K8cSqliteAdapter
        else -> K8cNoOpAdapter
    }
