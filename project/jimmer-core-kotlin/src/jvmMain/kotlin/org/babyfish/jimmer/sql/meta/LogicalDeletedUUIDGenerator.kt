package org.babyfish.jimmer.sql.meta

import java.util.UUID

open class LogicalDeletedUUIDGenerator : LogicalDeletedValueGenerator<UUID> {

    override fun generate(): UUID = UUID.randomUUID()
}
