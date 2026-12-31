package org.babyfish.jimmer.sql.meta

import org.babyfish.jimmer.sql.meta.impl.DatabaseIdentifiers
import java.util.Arrays
import java.util.Collections
import java.util.LinkedHashSet
import java.util.Objects

abstract class MultipleColumns(
    @JvmField protected val arr: Array<String>,
    @JvmField protected val embedded: Boolean
) : ColumnDefinition {

    private val comparableNameIndexMap: Map<String, Int>

    init {
        if (arr.size > 1 && !embedded) {
            throw IllegalArgumentException(
                "`embedded` must be true where there are several join columns: " +
                    Arrays.toString(arr)
            )
        }
        val map = HashMap<String, Int>()
        for (i in arr.indices) {
            map[DatabaseIdentifiers.comparableIdentifier(arr[i])] = i
        }
        comparableNameIndexMap = Collections.unmodifiableMap(map)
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
        if (other == null || javaClass != other.javaClass) return false
        other as MultipleColumns
        return embedded == other.embedded && Arrays.equals(arr, other.arr)
    }

    override fun hashCode(): Int {
        var result = Objects.hash(embedded)
        result = 31 * result + Arrays.hashCode(arr)
        return result
    }

    override fun toString(): String =
        "MultipleColumns{arr=${Arrays.toString(arr)}}"

    override fun toColumnNames(): Set<String> {
        val set = LinkedHashSet<String>((arr.size * 4 + 2) / 3)
        for (name in arr) {
            set.add(DatabaseIdentifiers.comparableIdentifier(name))
        }
        return set
    }

    override fun iterator(): Iterator<String> = arr.iterator()
}
