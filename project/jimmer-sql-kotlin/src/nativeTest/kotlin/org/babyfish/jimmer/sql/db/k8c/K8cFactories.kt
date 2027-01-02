package org.babyfish.jimmer.sql.db.k8c

import cn.enaium.k8c.api.ConnectionFactory
import cn.enaium.k8c.core.ConnectionFactories

internal fun createK8cConnectionFactory(url: String): ConnectionFactory =
    ConnectionFactories.get(url)
