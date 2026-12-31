package org.babyfish.jimmer.sql.ast.impl.mutation

import org.babyfish.jimmer.meta.ImmutableProp
import org.babyfish.jimmer.meta.ImmutableType
import org.babyfish.jimmer.meta.TargetLevel
import org.babyfish.jimmer.sql.ast.mutation.AffectedTable
import org.babyfish.jimmer.sql.ast.mutation.DeleteMode
import org.babyfish.jimmer.sql.exception.CircularDeletionException
import org.babyfish.jimmer.sql.runtime.MutationPath
import java.sql.Connection
import java.util.HashMap
import java.util.HashSet

open class DeleteContext : MutationContext {

    @JvmField
    val parent: DeleteContext?

    @JvmField
    val options: DeleteOptions

    @JvmField
    val con: Connection

    @JvmField
    val trigger: MutationTrigger?

    @JvmField
    val affectedRowCountMap: MutableMap<AffectedTable, Int>

    @JvmField
    val backProp: ImmutableProp?

    private var logicalDeleted: Boolean? = null

    private val idMutliMap: MutableMap<ImmutableType, MutableSet<Any?>>

    constructor(
        options: DeleteOptions,
        con: Connection,
        trigger: MutationTrigger?,
        affectedRowCountMap: MutableMap<AffectedTable, Int>,
        path: MutationPath
    ) : super(path) {
        val prop = path.prop
        val mappedBy = prop?.mappedBy
        if (mappedBy != null && !mappedBy.isColumnDefinition) {
            throw IllegalArgumentException(
                "The property \"" +
                    prop +
                    "\" does not reference child table"
            )
        }
        this.parent = null
        this.options = options
        this.con = con
        this.trigger = trigger
        this.affectedRowCountMap = affectedRowCountMap
        this.backProp = mappedBy
        this.idMutliMap = HashMap()
    }

    private constructor(
        parent: DeleteContext,
        prop: ImmutableProp?,
        backProp: ImmutableProp?
    ) : super(
        if (prop != null) {
            parent.path.to(prop)
        } else {
            parent.path.backFrom(backProp!!)
        }
    ) {
        if (prop != null) {
            if (!prop.isAssociation(TargetLevel.ENTITY) ||
                (!prop.isColumnDefinition && !prop.isMiddleTableDefinition)
            ) {
                throw IllegalArgumentException(
                    "The property \"" +
                        prop +
                        "\" is not association property with column defined or middle table"
                )
            }
        } else {
            val bp = backProp!!
            if (!bp.isAssociation(TargetLevel.ENTITY) ||
                (!bp.isColumnDefinition && !bp.isMiddleTableDefinition)
            ) {
                throw IllegalArgumentException(
                    "The back property \"" +
                        bp +
                        "\" is not association property with column defined or middle table"
                )
            }
        }
        this.parent = parent
        this.options = parent.options
        this.con = parent.con
        this.trigger = parent.trigger
        this.affectedRowCountMap = parent.affectedRowCountMap
        this.backProp = if (prop != null) null else backProp
        this.idMutliMap = parent.idMutliMap
    }

    open fun propOf(prop: ImmutableProp): DeleteContext {
        val mappedBy = prop.mappedBy
        return if (mappedBy != null) {
            DeleteContext(this, null, mappedBy)
        } else {
            DeleteContext(this, prop, null)
        }
    }

    open fun backPropOf(backProp: ImmutableProp): DeleteContext {
        val mappedBy = backProp.mappedBy
        return if (mappedBy != null) {
            DeleteContext(this, mappedBy, null)
        } else {
            DeleteContext(this, null, backProp)
        }
    }

    open fun isLogicalDeleted(): Boolean {
        var ld = logicalDeleted
        if (ld == null) {
            val info = path.type.logicalDeletedInfo
            when (options.mode) {
                DeleteMode.LOGICAL -> {
                    if (info == null) {
                        throw IllegalArgumentException(
                            "Cannot logically delete the object whose type is \"" +
                                path.type +
                                "\" because that type does not support logical deletion"
                        )
                    }
                    ld = true
                }
                DeleteMode.PHYSICAL -> ld = false
                else -> ld = info != null
            }
            logicalDeleted = ld
        }
        return ld
    }

    open fun getOptions(): DeleteOptions = options

    open fun addDisconnectedId(id: Any?) {
        val ids = idMutliMap.computeIfAbsent(path.type) { HashSet() }
        if (!ids.add(id)) {
            throw CircularDeletionException(path, id)
        }
    }
}
