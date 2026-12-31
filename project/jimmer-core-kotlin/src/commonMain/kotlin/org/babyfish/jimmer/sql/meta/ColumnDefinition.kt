package org.babyfish.jimmer.sql.meta

interface ColumnDefinition : Storage, Iterable<String> {

    val isEmbedded: Boolean

    val isForeignKey: Boolean

    fun size(): Int

    fun name(index: Int): String

    fun index(name: String?): Int

    fun indexByComparableIdentifier(identifier: String?): Int

    fun toColumnNames(): Set<String>
}
