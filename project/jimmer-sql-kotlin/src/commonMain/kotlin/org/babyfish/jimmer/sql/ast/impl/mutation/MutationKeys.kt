package org.babyfish.jimmer.sql.ast.impl.mutation

import org.babyfish.jimmer.meta.ImmutableProp
import org.babyfish.jimmer.meta.ImmutableType
import org.babyfish.jimmer.meta.LogicalDeletedInfo
import org.babyfish.jimmer.meta.immutablePropToOriginal
import org.babyfish.jimmer.meta.immutableTypeLogicalDeletedInfo
import org.babyfish.jimmer.meta.logicalDeletedInfoIsNe
import org.babyfish.jimmer.meta.logicalDeletedInfoProp
import org.babyfish.jimmer.meta.logicalDeletedInfoTypeIsBoolean
import org.babyfish.jimmer.meta.logicalDeletedInfoTypeIsEnum
import org.babyfish.jimmer.meta.logicalDeletedInfoTypeIsInt
import kotlin.jvm.JvmStatic

object MutationKeys {

    @JvmStatic
    fun activeStateKeyProp(type: ImmutableType): ImmutableProp? {
        val info = immutableTypeLogicalDeletedInfo(type)
        // Unlike boolean flags or generated deletion markers, enum/int flags can have several live values.
        return if (info != null && logicalDeletedInfoIsNe(info) &&
            (logicalDeletedInfoTypeIsEnum(info) || logicalDeletedInfoTypeIsInt(info))
        ) logicalDeletedInfoProp(info) else null
    }

    @JvmStatic
    fun matchingKeyProps(type: ImmutableType, keyProps: Collection<ImmutableProp>): Collection<ImmutableProp> {
        val prop = activeStateKeyProp(type)
        if (prop == null || keyProps.contains(prop)) {
            return keyProps
        }
        val props = ArrayList<ImmutableProp>(keyProps)
        addProp(props, prop)
        return props
    }

    @JvmStatic
    fun keyAndLogicalDeletedProps(
        type: ImmutableType,
        keyProps: Collection<ImmutableProp>
    ): List<ImmutableProp> {
        val props = ArrayList<ImmutableProp>(keyProps)
        val logicalDeletedInfo = immutableTypeLogicalDeletedInfo(type)
        if (logicalDeletedInfo != null) {
            addProp(props, logicalDeletedInfoProp(logicalDeletedInfo))
        }
        return props
    }

    @JvmStatic
    fun logicalDeletedConflictPredicate(type: ImmutableType): LogicalDeletedInfo? {
        val logicalDeletedInfo = immutableTypeLogicalDeletedInfo(type)
        return if (logicalDeletedInfo != null && logicalDeletedInfoTypeIsBoolean(logicalDeletedInfo)) {
            logicalDeletedInfo
        } else {
            null
        }
    }

    private fun addProp(props: MutableList<ImmutableProp>, prop: ImmutableProp) {
        val originalProp = immutablePropToOriginal(prop)
        for (existingProp in props) {
            if (immutablePropToOriginal(existingProp) === originalProp) {
                return
            }
        }
        props.add(prop)
    }
}
