package org.babyfish.jimmer.sql.ast.impl.value

import org.babyfish.jimmer.meta.ImmutableProp
import org.babyfish.jimmer.sql.ast.mutation.UpsertMask

abstract class AbstractPropertyGetter(
    @JvmField val alias: String?,
    @JvmField val prop: ImmutableProp,
    @JvmField val valueGetter: ValueGetter
) : PropertyGetter {

    override fun alias(): String? = this.alias

    override fun prop(): ImmutableProp = this.prop

    override fun metadata(): GetterMetadata = valueGetter.metadata()

    override fun hashCode(): Int =
        prop.hashCode() * 31 + valueGetter.hashCode()

    override fun equals(obj: Any?): Boolean {
        if (this === obj) {
            return true
        }
        if (obj !is AbstractPropertyGetter) {
            return false
        }
        return prop == obj.prop && valueGetter == obj.valueGetter
    }

    final override fun toString(): String =
        if (valueGetter is EmbeddedValueGetter) {
            toStringPrefix() + "." + valueGetter
        } else {
            toStringPrefix()
        }

    override fun isInsertable(
        conflictProps: Collection<ImmutableProp>,
        mask: UpsertMask<*>?
    ): Boolean {
        if (conflictProps.contains(prop)) {
            return true
        }
        if (mask == null) {
            return true
        }
        return isMutableByPaths(mask.insertablePaths)
    }

    override fun isUpdatable(
        conflictProps: Collection<ImmutableProp>,
        mask: UpsertMask<*>?
    ): Boolean {
        if (conflictProps.contains(prop)) {
            return false
        }
        if (mask == null) {
            return true
        }
        return isMutableByPaths(mask.updatablePaths)
    }

    private fun isMutableByPaths(paths: List<List<ImmutableProp>>?): Boolean {
        if (paths == null) {
            return true
        }
        for (path in paths) {
            if (isMutableByPath(path)) {
                return true
            }
        }
        return false
    }

    private fun isMutableByPath(path: List<ImmutableProp>): Boolean {
        if (prop != path[0]) {
            return false
        }
        if (path.size > 1) {
            if (valueGetter !is EmbeddedValueGetter) {
                return false
            }
            val deeperProps = path.subList(1, path.size)
            val currentDeeperProps = valueGetter.props()
            val size = deeperProps.size
            if (size > currentDeeperProps.size) {
                return false
            }
            for (i in 0 until size) {
                if (deeperProps[i] != currentDeeperProps[i]) {
                    return false
                }
            }
        }
        return true
    }

    abstract fun toStringPrefix(): String
}
