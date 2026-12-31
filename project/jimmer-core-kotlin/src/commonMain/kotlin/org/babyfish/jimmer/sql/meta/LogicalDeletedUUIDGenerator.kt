package org.babyfish.jimmer.sql.meta

import org.babyfish.jimmer.compat.PlatformUuid
import org.babyfish.jimmer.compat.randomUuid

open class LogicalDeletedUUIDGenerator : LogicalDeletedValueGenerator<PlatformUuid> {

    override fun generate(): PlatformUuid = randomUuid()
}
