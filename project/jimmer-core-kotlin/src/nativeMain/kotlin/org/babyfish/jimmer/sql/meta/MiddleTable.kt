package org.babyfish.jimmer.sql.meta

import org.babyfish.jimmer.meta.LogicalDeletedInfo

open class MiddleTable(
    open val tableName: String,
    open val columnDefinition: ColumnDefinition,
    open val targetColumnDefinition: ColumnDefinition,
    open val isReadonly: Boolean,
    open val isDeletionBySourcePrevented: Boolean,
    open val isDeletionByTargetPrevented: Boolean,
    open val isCascadeDeletedBySource: Boolean,
    open val isCascadeDeletedByTarget: Boolean,
    open val isDeletedWhenEndpointIsLogicallyDeleted: Boolean,
    open val logicalDeletedInfo: LogicalDeletedInfo?,
    open val filterInfo: JoinTableFilterInfo?
) : Storage {

    private var _inverse: MiddleTable? = null

    init {
        if (isDeletionBySourcePrevented && isCascadeDeletedBySource) {
            throw IllegalArgumentException(
                "`deletionBySourcePrevented` and `cascadeDeletedBySource` cannot be true at the same time"
            )
        }
        if (isDeletionByTargetPrevented && isCascadeDeletedByTarget) {
            throw IllegalArgumentException(
                "`deletionBySourceTarget` and `cascadeDeletedByTarget` cannot be true at the same time"
            )
        }
    }

    open val inverse: MiddleTable
        get() {
            var iv = _inverse
            if (iv == null) {
                iv = MiddleTable(
                    tableName,
                    targetColumnDefinition,
                    columnDefinition,
                    isReadonly,
                    isDeletionByTargetPrevented,
                    isDeletionBySourcePrevented,
                    isCascadeDeletedByTarget,
                    isCascadeDeletedBySource,
                    isDeletedWhenEndpointIsLogicallyDeleted,
                    logicalDeletedInfo,
                    filterInfo
                )
                _inverse = iv
            }
            return iv
        }

    override fun equals(other: Any?): Boolean {
        if (this === other) return true
        if (other == null || this::class != other::class) return false
        other as MiddleTable
        return isReadonly == other.isReadonly &&
            isDeletionBySourcePrevented == other.isDeletionBySourcePrevented &&
            isDeletionByTargetPrevented == other.isDeletionByTargetPrevented &&
            isCascadeDeletedBySource == other.isCascadeDeletedBySource &&
            isCascadeDeletedByTarget == other.isCascadeDeletedByTarget &&
            isDeletedWhenEndpointIsLogicallyDeleted == other.isDeletedWhenEndpointIsLogicallyDeleted &&
            tableName == other.tableName &&
            columnDefinition == other.columnDefinition &&
            targetColumnDefinition == other.targetColumnDefinition &&
            logicalDeletedInfo == other.logicalDeletedInfo &&
            filterInfo == other.filterInfo
    }

    override fun hashCode(): Int {
        var result = tableName.hashCode()
        result = 31 * result + columnDefinition.hashCode()
        result = 31 * result + targetColumnDefinition.hashCode()
        result = 31 * result + isReadonly.hashCode()
        result = 31 * result + isDeletionBySourcePrevented.hashCode()
        result = 31 * result + isDeletionByTargetPrevented.hashCode()
        result = 31 * result + isCascadeDeletedBySource.hashCode()
        result = 31 * result + isCascadeDeletedByTarget.hashCode()
        result = 31 * result + isDeletedWhenEndpointIsLogicallyDeleted.hashCode()
        result = 31 * result + (logicalDeletedInfo?.hashCode() ?: 0)
        result = 31 * result + (filterInfo?.hashCode() ?: 0)
        return result
    }

    override fun toString(): String =
        "MiddleTable{tableName='$tableName', definition=$columnDefinition, " +
            "targetDefinition=$targetColumnDefinition, readonly=$isReadonly, " +
            "deletionBySourcePrevented=$isDeletionBySourcePrevented, " +
            "deletionByTargetPrevented=$isDeletionByTargetPrevented, " +
            "cascadeDeletedBySource=$isCascadeDeletedBySource, " +
            "cascadeDeletedByTarget=$isCascadeDeletedByTarget, " +
            "deletedWhenEndpointIsLogicallyDeleted=$isDeletedWhenEndpointIsLogicallyDeleted, " +
            "logicalDeletedInfo=$logicalDeletedInfo, filterInfo=$filterInfo, inverse=$_inverse}"
}
