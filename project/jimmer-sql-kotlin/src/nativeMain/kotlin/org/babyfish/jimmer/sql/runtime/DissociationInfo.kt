package org.babyfish.jimmer.sql.runtime

import org.babyfish.jimmer.meta.ImmutableProp
import org.babyfish.jimmer.meta.TargetLevel
import org.babyfish.jimmer.meta.immutablePropIsReference
import org.babyfish.jimmer.sql.DissociateAction
import org.babyfish.jimmer.sql.meta.MetadataStrategy

class DissociationInfo(
    props: List<ImmutableProp>?,
    backProps: List<ImmutableProp>?
) {
    val props: List<ImmutableProp> =
        props ?: throw NullPointerException("`props` cannot be null")

    val backProps: List<ImmutableProp> =
        backProps ?: throw NullPointerException("`backProps` cannot be null")

    fun isDirectlyDeletable(strategy: MetadataStrategy): Boolean {
        for (backProp in backProps) {
            if (immutablePropIsReference(backProp, TargetLevel.PERSISTENT) &&
                backProp.dissociateAction != DissociateAction.LAX
            ) {
                return false
            }
        }
        return true
    }

    override fun hashCode(): Int = 31 * props.hashCode() + backProps.hashCode()

    override fun equals(other: Any?): Boolean {
        if (this === other) return true
        if (other !is DissociationInfo) return false
        return props == other.props && backProps == other.backProps
    }

    override fun toString(): String =
        "DissociationInfo{props=$props, backProps=$backProps}"
}
