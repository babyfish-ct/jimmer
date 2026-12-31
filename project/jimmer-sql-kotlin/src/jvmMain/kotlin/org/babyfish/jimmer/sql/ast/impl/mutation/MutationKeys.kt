package org.babyfish.jimmer.sql.ast.impl.mutation

import org.babyfish.jimmer.meta.ImmutableProp
import org.babyfish.jimmer.meta.ImmutableType
import org.babyfish.jimmer.meta.LogicalDeletedInfo

object MutationKeys {

    @JvmStatic
    fun activeStateKeyProp(type: ImmutableType): ImmutableProp? {
        val info = type.logicalDeletedInfo
        // Unlike boolean flags or generated deletion markers, enum/int flags can have several live values.
        return if (info != null && info.action is LogicalDeletedInfo.Action.Ne &&
            (info.type.isEnum || info.type == Int::class.javaPrimitiveType)
        ) info.prop else null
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
        val logicalDeletedInfo = type.logicalDeletedInfo
        if (logicalDeletedInfo != null) {
            addProp(props, logicalDeletedInfo.prop)
        }
        return props
    }

    @JvmStatic
    fun logicalDeletedConflictPredicate(type: ImmutableType): LogicalDeletedInfo? {
        val logicalDeletedInfo = type.logicalDeletedInfo
        return if (logicalDeletedInfo != null && logicalDeletedInfo.type == Boolean::class.javaPrimitiveType) {
            logicalDeletedInfo
        } else {
            null
        }
    }

    private fun addProp(props: MutableList<ImmutableProp>, prop: ImmutableProp) {
        val originalProp = prop.toOriginal()
        for (existingProp in props) {
            if (existingProp.toOriginal() === originalProp) {
                return
            }
        }
        props.add(prop)
    }
}
