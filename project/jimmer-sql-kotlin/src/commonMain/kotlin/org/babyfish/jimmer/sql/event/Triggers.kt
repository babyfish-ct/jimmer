package org.babyfish.jimmer.sql.event

import org.babyfish.jimmer.compat.PlatformClass
import org.babyfish.jimmer.meta.ImmutableProp
import org.babyfish.jimmer.meta.immutableTypeByJClass
import org.babyfish.jimmer.meta.ImmutableType
import org.babyfish.jimmer.meta.TypedProp
import org.babyfish.jimmer.runtime.ImmutableSpi
import org.babyfish.jimmer.sql.runtime.SqlConnection

interface Triggers {

    @Suppress("UNCHECKED_CAST")
    fun <E> addEntityListener(entityType: PlatformClass<E>, listener: EntityListener<E>) {
        addEntityListener(immutableTypeByJClass(entityType), listener as EntityListener<ImmutableSpi>)
    }

    @Suppress("UNCHECKED_CAST")
    fun <E> removeEntityListener(entityType: PlatformClass<E>, listener: EntityListener<E>) {
        removeEntityListener(immutableTypeByJClass(entityType), listener as EntityListener<ImmutableSpi>)
    }

    fun addEntityListener(immutableType: ImmutableType?, listener: EntityListener<*>)

    fun removeEntityListener(immutableType: ImmutableType?, listener: EntityListener<*>)

    fun addEntityListener(listener: EntityListener<*>)

    fun removeEntityListener(listener: EntityListener<*>)

    fun addAssociationListener(prop: TypedProp<*, *>, listener: AssociationListener) {
        addAssociationListener(prop.unwrap(), listener)
    }

    fun removeAssociationListener(prop: TypedProp<*, *>, listener: AssociationListener) {
        removeAssociationListener(prop.unwrap(), listener)
    }

    fun addAssociationListener(prop: ImmutableProp?, listener: AssociationListener)

    fun removeAssociationListener(prop: ImmutableProp?, listener: AssociationListener)

    fun addAssociationListener(listener: AssociationListener)

    fun removeAssociationListener(listener: AssociationListener)

    fun fireEntityTableChange(oldRow: Any?, newRow: Any?, con: SqlConnection?) {
        fireEntityTableChange(oldRow, newRow, con, null)
    }

    fun fireEntityTableChange(oldRow: Any?, newRow: Any?, con: SqlConnection?, reason: Any?)

    fun fireMiddleTableDelete(prop: ImmutableProp, sourceId: Any?, targetId: Any?, con: SqlConnection?) {
        fireMiddleTableDelete(prop, sourceId, targetId, con, null)
    }

    fun fireMiddleTableDelete(prop: ImmutableProp, sourceId: Any?, targetId: Any?, con: SqlConnection?, reason: Any?)

    fun fireMiddleTableInsert(prop: ImmutableProp, sourceId: Any?, targetId: Any?, con: SqlConnection?) {
        fireMiddleTableInsert(prop, sourceId, targetId, con, null)
    }

    fun fireMiddleTableInsert(prop: ImmutableProp, sourceId: Any?, targetId: Any?, con: SqlConnection?, reason: Any?)

    fun fireEntityEvict(type: ImmutableType, sourceId: Any?, con: SqlConnection?) {
        fireEntityEvict(type, sourceId, con, null)
    }

    fun fireEntityEvict(type: ImmutableType, sourceId: Any?, con: SqlConnection?, reason: Any?)

    fun fireAssociationEvict(prop: ImmutableProp, sourceId: Any?, con: SqlConnection?) {
        fireAssociationEvict(prop, sourceId, con, null)
    }

    fun fireAssociationEvict(prop: ImmutableProp, sourceId: Any?, con: SqlConnection?, reason: Any?)

    val isTransaction: Boolean
}
