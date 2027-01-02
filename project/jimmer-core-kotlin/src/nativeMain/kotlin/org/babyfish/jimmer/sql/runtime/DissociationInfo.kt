package org.babyfish.jimmer.sql.runtime

import org.babyfish.jimmer.meta.ImmutableProp
import org.babyfish.jimmer.meta.TargetLevel
import org.babyfish.jimmer.meta.isReference
import org.babyfish.jimmer.sql.DissociateAction
import org.babyfish.jimmer.sql.meta.MetadataStrategy
import org.babyfish.jimmer.sql.meta.MiddleTable
import org.babyfish.jimmer.sql.meta.Storage

class DissociationInfo(
    props: List<ImmutableProp>?,
    backProps: List<ImmutableProp>?
) {

    val props: List<ImmutableProp> =
        props ?: throw NullPointerException("`props` cannot be null")

    val backProps: List<ImmutableProp> =
        backProps ?: throw NullPointerException("`backProps` cannot be null")

    fun isDirectlyDeletable(strategy: MetadataStrategy): Boolean {
        var checkRequired = false
        for (backProp in backProps) {
            if (backProp.isReference(TargetLevel.PERSISTENT) &&
                backProp.dissociateAction != DissociateAction.LAX
            ) {
                checkRequired = true
                break
            }
            val storage: Storage? = backProp.getStorage(strategy)
            if (storage is MiddleTable && !storage.isCascadeDeletedByTarget) {
                checkRequired = true
                break
            }
        }
        if (!checkRequired) {
            for (prop in props) {
                val storage: Storage? = prop.getStorage(strategy)
                if (storage is MiddleTable && !storage.isCascadeDeletedBySource) {
                    checkRequired = true
                    break
                }
            }
        }
        return !checkRequired
    }

    override fun hashCode(): Int {
        var result = props.hashCode()
        result = 31 * result + backProps.hashCode()
        return result
    }

    override fun equals(other: Any?): Boolean {
        if (this === other) return true
        if (other == null || this::class != other::class) return false
        other as DissociationInfo
        return props == other.props && backProps == other.backProps
    }

    override fun toString(): String =
        "DissociationInfo{props=$props, backProps=$backProps}"
}
