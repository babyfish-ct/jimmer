package org.babyfish.jimmer.sql.runtime
import kotlin.jvm.JvmStatic

import org.babyfish.jimmer.meta.ImmutableProp
import org.babyfish.jimmer.meta.ImmutableType
import org.babyfish.jimmer.meta.TargetLevel
import org.babyfish.jimmer.meta.TypedProp
import org.babyfish.jimmer.meta.immutablePropIsTransient
import org.babyfish.jimmer.meta.immutablePropOpposite

/**
 * Native save/delete mutation path. JVM additionally exposes DTO JSON binding
 * and class-loader based conversion methods.
 */
class MutationPath private constructor(
    val type: ImmutableType,
    val prop: ImmutableProp?,
    val backProp: ImmutableProp?,
    val parent: MutationPath?
) {

    val typeName: String
        get() = type.toString()

    fun contains(prop: ImmutableProp): Boolean {
        if (this.prop === prop) return true
        return parent?.contains(prop) ?: false
    }

    fun contains(prop: TypedProp.Association<*, *>): Boolean = contains(prop.unwrap())

    fun contains(type: ImmutableType): Boolean {
        if (this.type === type) return true
        return parent?.contains(type) ?: false
    }

    override fun hashCode(): Int {
        var result = type.hashCode()
        result = 31 * result + (prop?.hashCode() ?: 0)
        result = 31 * result + (backProp?.hashCode() ?: 0)
        result = 31 * result + (parent?.hashCode() ?: 0)
        return result
    }

    override fun equals(other: Any?): Boolean {
        if (this === other) return true
        if (other == null || this::class != other::class) return false
        other as MutationPath
        return type === other.type &&
            prop == other.prop &&
            backProp == other.backProp &&
            parent == other.parent
    }

    override fun toString(): String {
        if (parent == null) return "<root>"
        if (prop != null) return "$parent.${prop.name}"
        return "$parent.[←${backProp!!.name}]"
    }

    fun export(): ExportedSavePath {
        val paths = ArrayList<MutationPath>()
        var p: MutationPath? = this
        while (p != null) {
            paths.add(p)
            p = p.parent
        }
        paths.reverse()
        val size = paths.size
        val nodes = ArrayList<ExportedSavePath.Node>(maxOf(0, size - 1))
        for (i in 1 until size) {
            val path = paths[i]
            if (path.prop != null) {
                nodes.add(
                    ExportedSavePath.Node(
                        path.prop.name,
                        path.prop.targetType.toString()
                    )
                )
            } else {
                nodes.add(
                    ExportedSavePath.Node(
                        "[←${path.backProp!!.name}]",
                        path.backProp.declaringType.toString()
                    )
                )
            }
        }
        return ExportedSavePath(paths[0].type.toString(), nodes)
    }

    fun to(prop: ImmutableProp): MutationPath = create(this, prop, null)

    fun backFrom(backReferenceProp: ImmutableProp): MutationPath {
        val opposite = immutablePropOpposite(backReferenceProp)
        if (opposite != null) {
            return to(opposite)
        }
        return create(this, null, backReferenceProp)
    }

    companion object {

        @JvmStatic
        fun root(type: ImmutableType): MutationPath =
            MutationPath(type, null, null, null)

        fun of(exportedPath: ExportedSavePath): MutationPath {
            var path = root(resolveType(exportedPath.rootTypeName))
            for (node in exportedPath.nodes) {
                val propName = node.prop
                if (propName.startsWith("[←") && propName.endsWith("]")) {
                    val backName = propName.substring(2, propName.length - 1)
                    val targetType = resolveType(node.targetTypeName)
                    val backProp = targetType.props[backName]
                        ?: throw IllegalArgumentException(
                            "No property '$backName' in type '$targetType'"
                        )
                    path = path.backFrom(backProp)
                } else {
                    val prop = path.type.props[propName]
                        ?: throw IllegalArgumentException(
                            "No property '$propName' in type '${path.type}'"
                        )
                    path = path.to(prop)
                }
            }
            return path
        }

        private fun resolveType(name: String): ImmutableType =
            ImmutableType.registeredTypes().firstOrNull {
                it.toString() == name ||
                    it.kotlinClass.qualifiedName == name ||
                    it.kotlinClass.simpleName == name
            } ?: throw IllegalArgumentException("Unknown immutable type '$name'")

        private fun create(
            parent: MutationPath,
            prop: ImmutableProp?,
            backProp: ImmutableProp?
        ): MutationPath {
            if (prop != null && backProp != null) {
                throw IllegalArgumentException(
                    "\"prop\" and \"backReferenceProp\" cannot be specified at the same time"
                )
            }
            if (prop != null) {
                if (!prop.isAssociation(TargetLevel.ENTITY) || immutablePropIsTransient(prop)) {
                    throw IllegalArgumentException("The property \"$prop\" is not association property")
                }
                if (!prop.declaringType.isAssignableFrom(parent.type)) {
                    throw IllegalArgumentException(
                        "The declaring type of property \"$prop\" is not assignable from \"${parent.type}\""
                    )
                }
                return MutationPath(
                    prop.targetType,
                    prop,
                    immutablePropOpposite(prop),
                    parent
                )
            }
            val back = backProp ?: throw NullPointerException("backProp cannot be null")
            if (!back.isAssociation(TargetLevel.ENTITY) || immutablePropIsTransient(back)) {
                throw IllegalArgumentException(
                    "The back reference property \"$back\" is not association property"
                )
            }
            if (!back.targetType.isAssignableFrom(parent.type)) {
                throw IllegalArgumentException(
                    "The target type of back reference property \"$back\" is not assignable from \"${back.declaringType}\""
                )
            }
            return MutationPath(
                back.declaringType,
                immutablePropOpposite(back),
                back,
                parent
            )
        }
    }
}
