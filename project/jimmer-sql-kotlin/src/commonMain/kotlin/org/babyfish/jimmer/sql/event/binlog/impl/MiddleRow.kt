package org.babyfish.jimmer.sql.event.binlog.impl

import org.babyfish.jimmer.compat.mergeImmutableParts
import kotlin.jvm.JvmField
import kotlin.jvm.JvmStatic
import org.babyfish.jimmer.runtime.ImmutableSpi

open class MiddleRow<S, T>(
    @JvmField val sourceId: S?,
    @JvmField val targetId: T?,
    @JvmField val deleted: Boolean?,
    @JvmField val filteredValue: Any?
) {

    override fun toString(): String =
        "MiddleRow{" +
            "sourceId=" + sourceId +
            ", targetId=" + targetId +
            ", deleted=" + deleted +
            ", filteredValue=" + filteredValue +
            '}'

    companion object {

        @JvmStatic
        fun <S, T> merge(oldRow: MiddleRow<S, T>?, newRow: MiddleRow<S, T>?): MiddleRow<S, T>? {
            if (oldRow == null) {
                return newRow
            }
            if (newRow == null) {
                return null
            }
            if (newRow.sourceId != null && newRow.targetId != null && newRow.deleted != null &&
                (oldRow.filteredValue == null || newRow.filteredValue != null)
            ) {
                return newRow
            }
            var sourceId = newRow.sourceId
            if (sourceId == null) {
                sourceId = oldRow.sourceId
            } else if (sourceId is ImmutableSpi) {
                @Suppress("UNCHECKED_CAST")
                sourceId = mergeImmutableParts(oldRow.sourceId, sourceId) as S?
            }
            var targetId = newRow.targetId
            if (targetId == null) {
                targetId = oldRow.targetId
            } else if (targetId is ImmutableSpi) {
                @Suppress("UNCHECKED_CAST")
                targetId = mergeImmutableParts(oldRow.targetId, targetId) as T?
            }
            return MiddleRow<S, T>(
                sourceId,
                targetId,
                newRow.deleted ?: oldRow.deleted,
                newRow.filteredValue ?: oldRow.filteredValue
            )
        }
    }
}
