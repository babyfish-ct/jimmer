package org.babyfish.jimmer.sql.meta

import org.babyfish.jimmer.meta.LogicalDeletedInfo
import java.util.Objects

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
        if (other == null || javaClass != other.javaClass) return false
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
            Objects.equals(logicalDeletedInfo, other.logicalDeletedInfo) &&
            Objects.equals(filterInfo, other.filterInfo)
    }

    override fun hashCode(): Int =
        Objects.hash(
            tableName,
            columnDefinition,
            targetColumnDefinition,
            isReadonly,
            isDeletionBySourcePrevented,
            isDeletionByTargetPrevented,
            isCascadeDeletedBySource,
            isCascadeDeletedByTarget,
            isDeletedWhenEndpointIsLogicallyDeleted,
            logicalDeletedInfo,
            filterInfo
        )

    override fun toString(): String =
        "MiddleTable{" +
            "tableName='$tableName', " +
            "definition=$columnDefinition, " +
            "targetDefinition=$targetColumnDefinition, " +
            "readonly=$isReadonly, " +
            "deletionBySourcePrevented=$isDeletionBySourcePrevented, " +
            "deletionByTargetPrevented=$isDeletionByTargetPrevented, " +
            "cascadeDeletedBySource=$isCascadeDeletedBySource, " +
            "cascadeDeletedByTarget=$isCascadeDeletedByTarget, " +
            "deletedWhenEndpointIsLogicallyDeleted=$isDeletedWhenEndpointIsLogicallyDeleted, " +
            "logicalDeletedInfo=$logicalDeletedInfo, " +
            "filterInfo=$filterInfo, " +
            "inverse=$_inverse" +
            "}"
}
