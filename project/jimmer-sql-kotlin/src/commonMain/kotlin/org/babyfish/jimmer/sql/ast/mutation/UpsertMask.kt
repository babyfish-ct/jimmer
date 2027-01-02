package org.babyfish.jimmer.sql.ast.mutation

import org.babyfish.jimmer.lang.NewChain
import org.babyfish.jimmer.meta.ImmutableProp
import org.babyfish.jimmer.meta.ImmutableType
import org.babyfish.jimmer.meta.TargetLevel
import org.babyfish.jimmer.meta.TypedProp
import org.babyfish.jimmer.meta.isReference
import org.babyfish.jimmer.sql.compat.PlatformClass
import org.babyfish.jimmer.sql.compat.immutableTypeOf

open class UpsertMask<E> private constructor(
    open val type: ImmutableType,
    open val insertablePaths: List<List<ImmutableProp>>?,
    open val updatablePaths: List<List<ImmutableProp>>?
) {

    private constructor(type: ImmutableType) : this(type, null, null)

    private constructor(
        base: UpsertMask<E>,
        insertablePath: List<ImmutableProp>?,
        updatablePath: List<ImmutableProp>?
    ) : this(
        base.type,
        addPath(base.insertablePaths, insertablePath),
        addPath(base.updatablePaths, updatablePath)
    )

    /**
     * Start with no entity properties selected for insertion. Conflict columns
     * and framework-required columns are still rendered independently of this
     * mask. Add the insertable properties explicitly after this call. If an
     * omitted database column is mandatory and has no default, insertion fails.
     */
    @NewChain
    open fun forbidInsert(): UpsertMask<E> {
        val paths = insertablePaths
        if (paths != null && paths.isEmpty()) {
            return this
        }
        return UpsertMask(type, emptyList(), updatablePaths)
    }

    /**
     * Select no entity properties for the update branch. A fake update can still
     * be rendered when required by id fetching, returning, or other save semantics.
     */
    @NewChain
    open fun forbidUpdate(): UpsertMask<E> {
        val paths = updatablePaths
        if (paths != null && paths.isEmpty()) {
            return this
        }
        return UpsertMask(type, insertablePaths, emptyList())
    }

    @NewChain
    open fun addInsertableProp(prop: ImmutableProp): UpsertMask<E> =
        addInsertablePath(prop)

    @NewChain
    open fun addInsertableProp(prop: TypedProp.Single<E, *>): UpsertMask<E> =
        addInsertablePath(prop)

    /**
     * Add insertable path, the type of first property must be embeddable
     *
     * @param props The properties of embeddable properties path
     * @return Another UpsertMask object which is not current object
     */
    @NewChain
    open fun addInsertablePath(vararg props: ImmutableProp): UpsertMask<E> =
        addInsertablePath0(ArrayList(props.toList()))

    /**
     * Add insertable path, the first property must be embeddable
     *
     * @param prop          The entity property whose type is embeddable
     * @param embeddedProps Deeper properties of embeddable path
     * @return Another UpsertMask object which is not current object
     */
    @NewChain
    open fun addInsertablePath(
        prop: TypedProp.Single<E, *>,
        vararg embeddedProps: TypedProp.Single<*, *>
    ): UpsertMask<E> = addInsertablePath0(toList(prop, embeddedProps))

    @NewChain
    open fun addUpdatableProp(prop: ImmutableProp): UpsertMask<E> =
        addUpdatablePath(prop)

    @NewChain
    open fun addUpdatableProp(prop: TypedProp.Single<E, *>): UpsertMask<E> =
        addUpdatablePath(prop)

    /**
     * Add updatable path, the type of first property must be embeddable
     *
     * @param props The properties of embeddable properties path
     * @return Another UpsertMask object which is not current object
     */
    @NewChain
    open fun addUpdatablePath(vararg props: ImmutableProp): UpsertMask<E> =
        addUpdatablePath0(ArrayList(props.toList()))

    /**
     * Add updatable path, the first property must be embeddable
     *
     * @param prop          The entity property whose type is embeddable
     * @param embeddedProps Deeper properties of embeddable path
     * @return Another UpsertMask object which is not current object
     */
    @NewChain
    open fun addUpdatablePath(
        prop: TypedProp.Single<E, *>,
        vararg embeddedProps: TypedProp.Single<*, *>
    ): UpsertMask<E> = addUpdatablePath0(toList(prop, embeddedProps))

    override fun toString(): String {
        val builder = StringBuilder()
        builder.append("UpsertMask {entityType = \"").append(type).append("\"")
        val insertablePathsValue = insertablePaths
        if (insertablePathsValue != null) {
            builder.append(", insertablePaths=[")
            appendPaths(builder, insertablePathsValue)
            builder.append(']')
        }
        val updatablePathsValue = updatablePaths
        if (updatablePathsValue != null) {
            builder.append(", updatablePaths=[")
            appendPaths(builder, updatablePathsValue)
            builder.append(']')
        }
        builder.append("}")
        return builder.toString()
    }

    private fun addInsertablePath0(props: List<ImmutableProp>): UpsertMask<E> {
        validateProps(props)
        return UpsertMask(this, props, null)
    }

    private fun addUpdatablePath0(props: List<ImmutableProp>): UpsertMask<E> {
        validateProps(props)
        return UpsertMask(this, null, props)
    }

    private fun validateProps(props: List<ImmutableProp>) {
        var type: ImmutableType? = this.type
        val len = props.size
        if (len == 0) {
            throw IllegalArgumentException("path cannot be empty")
        }
        for (i in 0 until len) {
            val prop = props[i]
            if (type == null) {
                throw IllegalArgumentException(
                    "Cannot access the property \"" +
                        prop +
                        "\" based on the existing path \"" +
                        path(props, i) +
                        "\" because the path is not embeddable type"
                )
            }
            if (prop.declaringType != type) {
                throw IllegalArgumentException(
                    "Cannot access the property \"" +
                        prop +
                        "\" based on the existing path \"" +
                        path(props, i) +
                        "\", the declaring type must be \"" +
                        type +
                        "\""
                )
            }
            type = prop.targetType
            if (type != null && type.isEntity) {
                type = type.idProp!!.targetType
            }
        }
    }

    private fun path(props: List<ImmutableProp>, end: Int): String {
        val builder = StringBuilder()
        builder.append(type)
        for (i in 0 until end) {
            val prop = props[i]
            builder.append("->").append(prop.name)
            if (prop.isReference(TargetLevel.ENTITY)) {
                builder.append("Id")
            }
        }
        return builder.toString()
    }

    private fun appendPaths(builder: StringBuilder, paths: List<List<ImmutableProp>>) {
        var addComma = false
        for (path in paths) {
            if (addComma) {
                builder.append(", ")
            } else {
                addComma = true
            }
            builder.append(this.path(path, path.size))
        }
    }

    companion object {
        fun <E> of(type: PlatformClass<E>): UpsertMask<E> {
            val immutableType = immutableTypeOf(type)
            if (!immutableType.isEntity) {
                throw IllegalArgumentException(
                    "The type \"$type\" is not entity"
                )
            }
            return UpsertMask(immutableType)
        }

        private fun addPath(
            paths: List<List<ImmutableProp>>?,
            path: List<ImmutableProp>?
        ): List<List<ImmutableProp>>? {
            if (path == null) {
                return paths
            }
            val newPaths = ArrayList<List<ImmutableProp>>(
                (paths?.size ?: 0) + 1
            )
            if (paths != null) {
                newPaths.addAll(paths)
            }
            newPaths.add(path.toList())
            return newPaths
        }

        private fun toList(
            prop: TypedProp.Single<*, *>,
            embeddedProps: Array<out TypedProp.Single<*, *>>?
        ): List<ImmutableProp> {
            val props = ArrayList<ImmutableProp>(
                1 + (embeddedProps?.size ?: 0)
            )
            props.add(prop.unwrap())
            if (embeddedProps != null) {
                for (embeddedProp in embeddedProps) {
                    props.add(embeddedProp.unwrap())
                }
            }
            return props
        }
    }
}
