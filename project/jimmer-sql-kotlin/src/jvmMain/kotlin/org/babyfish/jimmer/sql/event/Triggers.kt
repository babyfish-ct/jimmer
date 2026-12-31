package org.babyfish.jimmer.sql.event

import org.babyfish.jimmer.meta.ImmutableProp
import org.babyfish.jimmer.meta.ImmutableType
import org.babyfish.jimmer.meta.TypedProp
import org.babyfish.jimmer.runtime.ImmutableSpi
import java.sql.Connection

interface Triggers {

    @Suppress("UNCHECKED_CAST")
    fun <E> addEntityListener(entityType: Class<E>, listener: EntityListener<E>) {
        addEntityListener(ImmutableType.get(entityType), listener as EntityListener<ImmutableSpi>)
    }

    @Suppress("UNCHECKED_CAST")
    fun <E> removeEntityListener(entityType: Class<E>, listener: EntityListener<E>) {
        removeEntityListener(ImmutableType.get(entityType), listener as EntityListener<ImmutableSpi>)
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

    fun fireEntityTableChange(oldRow: Any?, newRow: Any?, con: Connection?) {
        fireEntityTableChange(oldRow, newRow, con, null)
    }

    fun fireEntityTableChange(oldRow: Any?, newRow: Any?, con: Connection?, reason: Any?)

    fun fireMiddleTableDelete(prop: ImmutableProp, sourceId: Any?, targetId: Any?, con: Connection?) {
        fireMiddleTableDelete(prop, sourceId, targetId, con, null)
    }

    fun fireMiddleTableDelete(prop: ImmutableProp, sourceId: Any?, targetId: Any?, con: Connection?, reason: Any?)

    fun fireMiddleTableInsert(prop: ImmutableProp, sourceId: Any?, targetId: Any?, con: Connection?) {
        fireMiddleTableInsert(prop, sourceId, targetId, con, null)
    }

    fun fireMiddleTableInsert(prop: ImmutableProp, sourceId: Any?, targetId: Any?, con: Connection?, reason: Any?)

    fun fireEntityEvict(type: ImmutableType, sourceId: Any?, con: Connection?) {
        fireEntityEvict(type, sourceId, con, null)
    }

    fun fireEntityEvict(type: ImmutableType, sourceId: Any?, con: Connection?, reason: Any?)

    fun fireAssociationEvict(prop: ImmutableProp, sourceId: Any?, con: Connection?) {
        fireAssociationEvict(prop, sourceId, con, null)
    }

    fun fireAssociationEvict(prop: ImmutableProp, sourceId: Any?, con: Connection?, reason: Any?)

    val isTransaction: Boolean
}
