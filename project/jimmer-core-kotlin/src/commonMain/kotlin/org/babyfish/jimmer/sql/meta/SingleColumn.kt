package org.babyfish.jimmer.sql.meta

import org.babyfish.jimmer.sql.meta.impl.DatabaseIdentifiers

open class SingleColumn(
    open val name: String,
    override val isForeignKey: Boolean,
    sqlElementType: String?,
    sqlType: String?
) : ColumnDefinition {

    open val sqlElementType: String? =
        if (sqlElementType != null && sqlElementType.isNotEmpty()) sqlElementType else null

    open val sqlType: String? =
        if (sqlType != null && sqlType.isNotEmpty()) sqlType else null

    override val isEmbedded: Boolean
        get() = false

    override fun size(): Int = 1

    override fun name(index: Int): String {
        if (index != 0) {
            throw IndexOutOfBoundsException()
        }
        return name
    }

    override fun index(name: String?): Int =
        if (this.name == name) 0 else -1

    override fun indexByComparableIdentifier(identifier: String?): Int {
        if (identifier == null) {
            return -1
        }
        return if (
            DatabaseIdentifiers.comparableIdentifier(this.name) ==
            DatabaseIdentifiers.comparableIdentifier(identifier)
        ) 0 else -1
    }

    override fun toColumnNames(): Set<String> =
        setOf(DatabaseIdentifiers.comparableIdentifier(name))

    override fun iterator(): Iterator<String> =
        setOf(name).iterator()

    override fun equals(other: Any?): Boolean {
        if (this === other) return true
        if (other == null || this::class != other::class) return false
        other as SingleColumn
        return isForeignKey == other.isForeignKey && name == other.name
    }

    override fun hashCode(): Int = listOf(name, isForeignKey).hashCode()

    override fun toString(): String = "SingleColumn{name='$name'}"
}
