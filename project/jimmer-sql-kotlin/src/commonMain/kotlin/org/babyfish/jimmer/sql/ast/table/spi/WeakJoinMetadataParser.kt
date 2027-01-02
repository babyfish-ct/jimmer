package org.babyfish.jimmer.sql.ast.table.spi

import org.babyfish.jimmer.sql.compat.PlatformClass

interface WeakJoinMetadataParser {

    fun parse(weakJoinType: PlatformClass<*>): WeakJoinMetadata
}
