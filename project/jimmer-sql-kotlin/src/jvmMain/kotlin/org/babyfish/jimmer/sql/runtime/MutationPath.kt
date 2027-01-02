package org.babyfish.jimmer.sql.runtime

import org.babyfish.jimmer.json.DtoJsonBinding
import org.babyfish.jimmer.json.JsonIgnore
import org.babyfish.jimmer.meta.ImmutableProp
import org.babyfish.jimmer.meta.ImmutableType
import org.babyfish.jimmer.meta.TargetLevel
import org.babyfish.jimmer.meta.TypedProp
import java.util.Collections
import java.util.Objects

@DtoJsonBinding.Generated(MutationPath.JsonBinding::class)
class MutationPath private constructor(
    @get:JsonIgnore val type: ImmutableType,
    @get:JsonIgnore val prop: ImmutableProp?,
    @get:JsonIgnore val backProp: ImmutableProp?,
    val parent: MutationPath?,
) {

    class JsonBinding : DtoJsonBinding(MutationPath::class.java, null, null, null) {
        init {
            property("typeName", "getTypeName", false, true, { path -> (path as MutationPath).typeName }, null)
            property("parent", "getParent", false, true, { path -> (path as MutationPath).parent }, null)
        }
    }

    val typeName: String
        get() = type.toString()

    fun contains(prop: ImmutableProp): Boolean {
        if (this.prop === prop) {
            return true
        }
        return parent?.contains(prop) ?: false
    }

    fun contains(prop: TypedProp.Association<*, *>): Boolean = contains(prop.unwrap())

    fun contains(type: ImmutableType): Boolean {
        if (this.type === type) {
            return true
        }
        return parent?.contains(type) ?: false
    }

    fun contains(type: Class<*>): Boolean = contains(ImmutableType.get(type))

    override fun hashCode(): Int = Objects.hash(type, prop, backProp, parent)

    override fun equals(other: Any?): Boolean {
        if (this === other) return true
        if (other == null || javaClass != other.javaClass) return false
        other as MutationPath
        return type === other.type &&
            prop == other.prop &&
            backProp == other.backProp &&
            parent == other.parent
    }

    override fun toString(): String {
        if (parent == null) {
            return "<root>"
        }
        if (prop != null) {
            return "$parent.${prop.name}"
        }
        return "$parent.[←${backProp!!.name}]"
    }

    fun export(): ExportedSavePath {
        val paths = ArrayList<MutationPath>()
        var p: MutationPath? = this
        while (p != null) {
            paths.add(p)
            p = p.parent
        }
        Collections.reverse(paths)
        val size = paths.size
        val nodes = ArrayList<ExportedSavePath.Node>(size - 1)
        for (i in 1 until size) {
            val path = paths[i]
            if (path.prop != null) {
                nodes.add(
                    ExportedSavePath.Node(
                        path.prop.name,
                        path.prop.targetType!!.toString()
                    )
                )
            } else {
                nodes.add(
                    ExportedSavePath.Node(
                        "[←${backProp!!.name}]",
                        backProp.declaringType.toString()
                    )
                )
            }
        }
        return ExportedSavePath(paths[0].type.toString(), nodes)
    }

    companion object {

        @JvmStatic
        fun root(type: ImmutableType): MutationPath =
            MutationPath(
                Objects.requireNonNull(type, "`type` cannot be null"),
                null,
                null,
                null
            )

        @JvmStatic
        fun of(path: ExportedSavePath): MutationPath {
            val rootType: Class<*> = try {
                Class.forName(path.rootTypeName)
            } catch (ex: ClassNotFoundException) {
                throw IllegalArgumentException(
                    "The root type \"" +
                        path.rootTypeName +
                        "\" does not exist"
                )
            }
            return of(path, rootType)
        }

        @JvmStatic
        fun of(path: ExportedSavePath, classLoader: ClassLoader): MutationPath {
            val rootType: Class<*> = try {
                Class.forName(path.rootTypeName, true, classLoader)
            } catch (ex: ClassNotFoundException) {
                throw IllegalArgumentException(
                    "The root type \"" +
                        path.rootTypeName +
                        "\" does not exist"
                )
            }
            return of(path, rootType)
        }

        private fun of(path: ExportedSavePath, rootType: Class<*>): MutationPath {
            var mutationPath = MutationPath(ImmutableType.get(rootType), null, null, null)
            for (node in path.nodes) {
                val prop = mutationPath.type.getProp(node.prop)
                mutationPath = mutationPath.to(prop)
            }
            return mutationPath
        }

        private fun create(parent: MutationPath, prop: ImmutableProp?, backProp: ImmutableProp?): MutationPath {
            if (prop != null && backProp != null) {
                throw IllegalArgumentException(
                    "\"prop\" and \"backReferenceProp\" cannot be specified at the same time"
                )
            }
            return if (prop != null) {
                if (!prop.isAssociation(TargetLevel.ENTITY) || prop.isTransient) {
                    throw IllegalArgumentException("The property \"$prop\" is not association property")
                }
                if (!prop.declaringType.isAssignableFrom(parent.type)) {
                    throw IllegalArgumentException(
                        "The declaring type of property \"" +
                            prop +
                            "\" is not assignable from \"" +
                            parent.type +
                            "\""
                    )
                }
                MutationPath(prop.targetType!!, prop, prop.opposite, parent)
            } else {
                if (!backProp!!.isAssociation(TargetLevel.ENTITY) || backProp.isTransient) {
                    throw IllegalArgumentException(
                        "The back reference property \"" +
                            backProp +
                            "\" is not association property"
                    )
                }
                if (!backProp.targetType!!.isAssignableFrom(parent.type)) {
                    throw IllegalArgumentException(
                        "The target type of back reference property \"" +
                            backProp +
                            "\" is not assignable from \"" +
                            backProp.declaringType +
                            "\""
                    )
                }
                MutationPath(backProp.declaringType, backProp.opposite, backProp, parent)
            }
        }
    }

    fun to(prop: ImmutableProp): MutationPath = create(this, prop, null)

    fun backFrom(backReferenceProp: ImmutableProp): MutationPath {
        val prop = backReferenceProp.opposite
        if (prop != null) {
            return to(prop)
        }
        return create(this, null, backReferenceProp)
    }
}
