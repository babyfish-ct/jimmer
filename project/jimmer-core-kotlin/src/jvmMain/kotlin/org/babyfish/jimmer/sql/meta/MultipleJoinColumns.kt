package org.babyfish.jimmer.sql.meta

import org.babyfish.jimmer.sql.meta.impl.DatabaseIdentifiers
import java.util.Arrays
import java.util.Objects

open class MultipleJoinColumns(
    referencedColumnMap: Map<String, String>,
    embedded: Boolean,
    override val isForeignKey: Boolean
) : MultipleColumns(referencedColumnMap.keys.toTypedArray(), embedded) {

    private val referencedColumnNames: Array<String> =
        referencedColumnMap.values.toTypedArray()

    open fun referencedName(index: Int): String = referencedColumnNames[index]

    open fun referencedIndex(referencedName: String): Int {
        val comparableName = DatabaseIdentifiers.comparableIdentifier(referencedName)
        val size = size()
        for (i in 0 until size) {
            if (comparableName == DatabaseIdentifiers.comparableIdentifier(referencedName)) {
                return i
            }
        }
        throw IllegalArgumentException(
            "There is no referenced column \"$comparableName\""
        )
    }

    override fun equals(other: Any?): Boolean {
        if (this === other) return true
        if (other == null || javaClass != other.javaClass) return false
        if (!super.equals(other)) return false
        other as MultipleJoinColumns
        return isForeignKey == other.isForeignKey &&
            Arrays.equals(referencedColumnNames, other.referencedColumnNames)
    }

    override fun hashCode(): Int {
        var result = Objects.hash(super.hashCode(), isForeignKey)
        result = 31 * result + Arrays.hashCode(referencedColumnNames)
        return result
    }

    override fun toString(): String =
        "MultipleJoinColumns{" +
            "arr=${Arrays.toString(arr)}, " +
            "embedded=$embedded, " +
            "referencedColumnNames=${Arrays.toString(referencedColumnNames)}, " +
            "isForeignKey=$isForeignKey" +
            "}"
}
