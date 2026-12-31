package org.babyfish.jimmer.sql.ast.table.spi

interface WeakJoinMetadataParser {

    fun parse(weakJoinType: Class<*>): WeakJoinMetadata
}
