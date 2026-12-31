package org.babyfish.jimmer.sql.meta

import org.babyfish.jimmer.compat.PlatformClass
import org.babyfish.jimmer.compat.PlatformUuid
import org.babyfish.jimmer.compat.randomUuid

open class UUIDIdGenerator : UserIdGenerator<PlatformUuid> {

    override fun generate(entityType: PlatformClass<*>?): PlatformUuid = randomUuid()
}
