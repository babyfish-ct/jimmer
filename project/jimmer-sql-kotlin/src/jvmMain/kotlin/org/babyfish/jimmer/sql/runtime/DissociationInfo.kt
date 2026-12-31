package org.babyfish.jimmer.sql.runtime

import org.babyfish.jimmer.meta.ImmutableProp
import org.babyfish.jimmer.meta.TargetLevel
import org.babyfish.jimmer.sql.DissociateAction
import org.babyfish.jimmer.sql.meta.MetadataStrategy
import org.babyfish.jimmer.sql.meta.MiddleTable
import org.babyfish.jimmer.sql.meta.Storage
import java.util.Objects

class DissociationInfo(
    props: List<@JvmSuppressWildcards ImmutableProp>?,
    backProps: List<@JvmSuppressWildcards ImmutableProp>?
) {

    val props: List<ImmutableProp> = Objects.requireNonNull(props, "`props` cannot be null")!!

    val backProps: List<ImmutableProp> = Objects.requireNonNull(backProps, "`backProps` cannot be null")!!

    fun isDirectlyDeletable(strategy: MetadataStrategy): Boolean {
        var checkRequired = false
        for (backProp in backProps) {
            if (backProp.isReference(TargetLevel.PERSISTENT) && backProp.dissociateAction != DissociateAction.LAX) {
                checkRequired = true
                break
            }
            val storage: Storage? = backProp.getStorage(strategy)
            if (storage is MiddleTable) {
                if (!storage.isCascadeDeletedByTarget) {
                    checkRequired = true
                    break
                }
            }
        }
        if (!checkRequired) {
            for (prop in props) {
                val storage: Storage? = prop.getStorage(strategy)
                if (storage is MiddleTable) {
                    if (!storage.isCascadeDeletedBySource) {
                        checkRequired = true
                        break
                    }
                }
            }
        }
        return !checkRequired
    }

    override fun hashCode(): Int = Objects.hash(props, backProps)

    override fun equals(other: Any?): Boolean {
        if (this === other) return true
        if (other == null || javaClass != other.javaClass) return false
        val that = other as DissociationInfo
        return props == that.props && backProps == that.backProps
    }

    override fun toString(): String =
        "DissociationInfo{props=$props, backProps=$backProps}"
}
