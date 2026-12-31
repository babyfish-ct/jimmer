package org.babyfish.jimmer.sql.event.impl

import org.babyfish.jimmer.meta.ImmutableProp
import org.babyfish.jimmer.meta.ImmutableType
import org.babyfish.jimmer.meta.TargetLevel
import org.babyfish.jimmer.meta.immutablePropIsColumnDefinition
import org.babyfish.jimmer.meta.immutablePropOpposite
import org.babyfish.jimmer.meta.isAssociation
import org.babyfish.jimmer.runtime.ImmutableSpi
import org.babyfish.jimmer.sql.event.AssociationEvent
import org.babyfish.jimmer.sql.event.AssociationListener
import org.babyfish.jimmer.sql.event.ChangedRef
import org.babyfish.jimmer.sql.event.EntityEvent
import org.babyfish.jimmer.sql.event.EntityListener
import org.babyfish.jimmer.sql.event.Triggers
import org.babyfish.jimmer.sql.runtime.SqlConnection
import org.babyfish.jimmer.sql.runtime.SqlClientImplementor

open class TriggersImpl(private val transaction: Boolean) : Triggers {

    private var _sqlClient: SqlClientImplementor? = null

    private val globalEntityListeners = mutableListOf<EntityListener<ImmutableSpi>>()
    private val globalAssociationListeners = mutableListOf<AssociationListener>()
    private val entityTableListenerMap = mutableMapOf<ImmutableType, MutableList<EntityListener<ImmutableSpi>>>()
    private val associationListenerMap = mutableMapOf<ImmutableProp, MutableList<AssociationListener>>()

    open fun initialize(sqlClient: SqlClientImplementor?) {
        if (this._sqlClient != null) {
            throw IllegalStateException("sqlClient cannot be changed after initialized")
        }
        if (sqlClient == null) {
            throw IllegalArgumentException("sqlClient cannot be null")
        }
        this._sqlClient = sqlClient
    }

    override fun addEntityListener(listener: EntityListener<*>) {
        addEntityListener(null as ImmutableType?, listener)
    }

    @Suppress("UNCHECKED_CAST")
    override fun addEntityListener(immutableType: ImmutableType?, listener: EntityListener<*>) {
        val typed = listener as EntityListener<ImmutableSpi>
        if (immutableType == null) {
            globalEntityListeners.add(typed)
        } else {
            entityTableListenerMap.getOrPut(immutableType) { mutableListOf() }.add(typed)
        }
    }

    override fun removeEntityListener(listener: EntityListener<*>) {
        removeEntityListener(null as ImmutableType?, listener)
    }

    override fun removeEntityListener(immutableType: ImmutableType?, listener: EntityListener<*>) {
        if (immutableType == null) {
            globalEntityListeners.remove(listener)
        } else {
            entityTableListenerMap[immutableType]?.remove(listener)
        }
    }

    override fun addAssociationListener(listener: AssociationListener) {
        addAssociationListener(null as ImmutableProp?, listener)
    }

    override fun addAssociationListener(prop: ImmutableProp?, listener: AssociationListener) {
        if (prop != null && !prop.declaringType.isEntity) {
            throw IllegalArgumentException("\"$prop\" is not declared in entity")
        }
        if (prop == null) {
            globalAssociationListeners.add(listener)
        } else {
            associationListenerMap.getOrPut(prop) { mutableListOf() }.add(listener)
        }
    }

    override fun removeAssociationListener(listener: AssociationListener) {
        removeAssociationListener(null as ImmutableProp?, listener)
    }

    override fun removeAssociationListener(prop: ImmutableProp?, listener: AssociationListener) {
        if (prop != null && !prop.declaringType.isEntity) {
            throw IllegalArgumentException("\"$prop\" is not declared in entity")
        }
        if (prop == null) {
            globalAssociationListeners.remove(listener)
        } else {
            associationListenerMap[prop]?.remove(listener)
        }
    }

    override fun fireEntityTableChange(
        oldRow: Any?,
        newRow: Any?,
        con: SqlConnection?,
        reason: Any?
    ) {
        if (oldRow == null && newRow == null) return
        if (oldRow != null && oldRow !is ImmutableSpi) {
            throw IllegalArgumentException("oldRow must be immutable")
        }
        if (newRow != null && newRow !is ImmutableSpi) {
            throw IllegalArgumentException("newRow must be immutable")
        }
        val event = EntityEvent<ImmutableSpi>(oldRow as ImmutableSpi?, newRow as ImmutableSpi?, con, reason)
        val listeners = entityListeners(event.affectedTypes)
        var throwable: Throwable? = null
        for (listener in listeners) {
            throwable = fireSafely(throwable) { listener.onChange(event) }
        }
        throwable = fireAssociationEventByEntityEvent(event, throwable)
        rethrow(throwable)
    }

    override fun fireMiddleTableDelete(
        prop: ImmutableProp,
        sourceId: Any?,
        targetId: Any?,
        con: SqlConnection?,
        reason: Any?
    ) {
        val mappedBy = prop.mappedBy
        if (mappedBy != null) {
            fireMiddleTableDeleteImpl(mappedBy, targetId, sourceId, con, reason)
        } else {
            fireMiddleTableDeleteImpl(prop, sourceId, targetId, con, reason)
        }
    }

    private fun fireMiddleTableDeleteImpl(
        prop: ImmutableProp,
        sourceId: Any?,
        targetId: Any?,
        con: SqlConnection?,
        reason: Any?
    ) {
        val inverseProp = immutablePropOpposite(prop)
        val listeners = associationListeners(prop)
        val inverseListeners = associationListeners(inverseProp)
        var throwable: Throwable? = null
        if (listeners.isNotEmpty()) {
            val e = AssociationEvent(prop, sourceId, targetId, null, con, reason)
            for (listener in listeners) {
                throwable = fireSafely(throwable) { listener.onChange(e) }
            }
        }
        if (inverseListeners.isNotEmpty() && inverseProp != null) {
            val e = AssociationEvent(inverseProp, targetId, sourceId, null, con, reason)
            for (listener in inverseListeners) {
                throwable = fireSafely(throwable) { listener.onChange(e) }
            }
        }
        rethrow(throwable)
    }

    override fun fireMiddleTableInsert(
        prop: ImmutableProp,
        sourceId: Any?,
        targetId: Any?,
        con: SqlConnection?,
        reason: Any?
    ) {
        val mappedBy = prop.mappedBy
        if (mappedBy != null) {
            fireMiddleTableInsertImpl(mappedBy, targetId, sourceId, con, reason)
        } else {
            fireMiddleTableInsertImpl(prop, sourceId, targetId, con, reason)
        }
    }

    private fun fireMiddleTableInsertImpl(
        prop: ImmutableProp,
        sourceId: Any?,
        targetId: Any?,
        con: SqlConnection?,
        reason: Any?
    ) {
        val inverseProp = immutablePropOpposite(prop)
        val listeners = associationListeners(prop)
        val inverseListeners = associationListeners(inverseProp)
        var throwable: Throwable? = null
        if (listeners.isNotEmpty()) {
            val e = AssociationEvent(prop, sourceId, null, targetId, con, reason)
            for (listener in listeners) {
                throwable = fireSafely(throwable) { listener.onChange(e) }
            }
        }
        if (inverseListeners.isNotEmpty() && inverseProp != null) {
            val e = AssociationEvent(inverseProp, targetId, null, sourceId, con, reason)
            for (listener in inverseListeners) {
                throwable = fireSafely(throwable) { listener.onChange(e) }
            }
        }
        rethrow(throwable)
    }

    override fun fireEntityEvict(type: ImmutableType, sourceId: Any?, con: SqlConnection?, reason: Any?) {
        val ctx = EvictContext.get()
        if (ctx != null && !ctx.add(type, sourceId)) return
        val listeners = entityListeners(type)
        if (listeners.isNotEmpty()) {
            var throwable: Throwable? = null
            val e = EntityEvent.evict<ImmutableSpi>(type, sourceId, con, reason)
            for (listener in listeners) {
                throwable = fireSafely(throwable) { listener.onChange(e) }
            }
            throwable = fireAssociationEventByEntityEvent(e, throwable)
            rethrow(throwable)
        }
    }

    override fun fireAssociationEvict(prop: ImmutableProp, sourceId: Any?, con: SqlConnection?, reason: Any?) {
        val ctx = EvictContext.get()
        if (ctx != null && !ctx.add(prop, sourceId)) return
        val listeners = associationListeners(prop)
        var throwable: Throwable? = null
        val e = AssociationEvent(prop, sourceId, con, reason)
        for (listener in listeners) {
            throwable = fireSafely(throwable) { listener.onChange(e) }
        }
        rethrow(throwable)
    }

    private fun entityListeners(type: ImmutableType): List<EntityListener<ImmutableSpi>> =
        entityListeners(listOf(type))

    private fun entityListeners(types: Collection<ImmutableType>): List<EntityListener<ImmutableSpi>> {
        val listeners = globalEntityListeners.toMutableList()
        val allTypes = linkedSetOf<ImmutableType>()
        for (type in types) allTypes.addAll(type.allTypes)
        for (type in allTypes) {
            entityTableListenerMap[type]?.let { listeners.addAll(it) }
        }
        return listeners
    }

    private fun associationListeners(prop: ImmutableProp?): List<AssociationListener> {
        if (prop == null) return emptyList()
        val listeners = globalAssociationListeners.toMutableList()
        associationListenerMap[prop]?.let { listeners.addAll(it) }
        return listeners
    }

    override val isTransaction: Boolean
        get() = transaction

    private fun fireAssociationEventByEntityEvent(event: EntityEvent<*>, throwable: Throwable?): Throwable? {
        var result = throwable
        if (!event.isEvict) {
            val props = linkedSetOf<ImmutableProp>()
            for (affectedType in event.affectedTypes) {
                if (affectedType.isEntity) {
                    props.addAll(affectedType.props.values)
                }
            }
            for (prop in props) {
                if (immutablePropIsColumnDefinition(prop) && prop.isAssociation(TargetLevel.PERSISTENT)) {
                    val changedRef: ChangedRef<Any?>? = event.getChangedRef<Any?>(prop)
                    if (changedRef != null) {
                        val fkRef = changedRef.toIdRef<Any?>()
                        val childId = event.id
                        val oldFk = fkRef.oldValue
                        val newFk = fkRef.newValue
                        val con = event.connection
                        val reason = event.reason
                        val inverseProp = immutablePropOpposite(prop)
                        val listeners = associationListeners(prop)
                        val inverseListeners = associationListeners(inverseProp)
                        if (listeners.isNotEmpty()) {
                            val e = AssociationEvent(prop, childId, oldFk, newFk, con, reason)
                            for (listener in listeners) {
                                result = fireSafely(result) { listener.onChange(e) }
                            }
                        }
                        if (inverseListeners.isNotEmpty() && inverseProp != null) {
                            if (oldFk != null) {
                                val e = AssociationEvent(inverseProp, oldFk, childId, null, con, reason)
                                for (listener in inverseListeners) {
                                    result = fireSafely(result) { listener.onChange(e) }
                                }
                            }
                            if (newFk != null) {
                                val e = AssociationEvent(inverseProp, newFk, null, childId, con, reason)
                                for (listener in inverseListeners) {
                                    result = fireSafely(result) { listener.onChange(e) }
                                }
                            }
                        }
                    }
                }
            }
        }
        return result
    }

    private fun rethrow(throwable: Throwable?) {
        if (throwable is RuntimeException) throw throwable
        if (throwable != null) throw throwable as Error
    }

    private inline fun fireSafely(throwable: Throwable?, block: () -> Unit): Throwable? =
        try {
            block()
            throwable
        } catch (ex: RuntimeException) {
            throwable ?: ex
        } catch (ex: Error) {
            throwable ?: ex
        }
}
