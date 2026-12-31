package org.babyfish.jimmer.sql.meta

import org.babyfish.jimmer.sql.meta.impl.DatabaseIdentifiers

abstract class MultipleColumns(
    protected val arr: Array<String>,
    protected val embedded: Boolean
) : ColumnDefinition {

    private val comparableNameIndexMap: Map<String, Int>

    init {
        if (arr.size > 1 && !embedded) {
            throw IllegalArgumentException(
                "`embedded` must be true where there are several join columns: " +
                    arr.contentToString()
            )
        }
        val map = HashMap<String, Int>()
        for (i in arr.indices) {
            map[DatabaseIdentifiers.comparableIdentifier(arr[i])] = i
        }
        comparableNameIndexMap = map.toMap()
    }

    override val isEmbedded: Boolean
        get() = embedded

    override fun size(): Int = arr.size

    override fun name(index: Int): String = arr[index]

    override fun index(name: String?): Int {
        for (i in arr.indices) {
            if (arr[i] == name) {
                return i
            }
        }
        return -1
    }

    override fun indexByComparableIdentifier(identifier: String?): Int {
        if (identifier == null) {
            return -1
        }
        return comparableNameIndexMap[DatabaseIdentifiers.comparableIdentifier(identifier)] ?: -1
    }

    override fun equals(other: Any?): Boolean {
        if (this === other) return true
        if (other == null || this::class != other::class) return false
        other as MultipleColumns
        return embedded == other.embedded && arr.contentEquals(other.arr)
    }

    override fun hashCode(): Int {
        var result = listOf(embedded).hashCode()
        result = 31 * result + arr.contentHashCode()
        return result
    }

    override fun toString(): String =
        "MultipleColumns{arr=${arr.contentToString()}}"

    override fun toColumnNames(): Set<String> {
        val set = linkedSetOf<String>()
        for (name in arr) {
            set.add(DatabaseIdentifiers.comparableIdentifier(name))
        }
        return set
    }

    override fun iterator(): Iterator<String> = arr.iterator()
}
