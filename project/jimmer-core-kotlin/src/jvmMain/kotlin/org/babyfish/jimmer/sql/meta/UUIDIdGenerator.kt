package org.babyfish.jimmer.sql.meta

import java.util.UUID

open class UUIDIdGenerator : UserIdGenerator<UUID> {

    override fun generate(entityType: Class<*>?): UUID = UUID.randomUUID()
}
