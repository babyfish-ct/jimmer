package org.babyfish.jimmer.sql.event.impl

import org.babyfish.jimmer.meta.ImmutableProp
import org.babyfish.jimmer.meta.ImmutableType
import org.babyfish.jimmer.meta.TargetLevel
import org.babyfish.jimmer.runtime.ImmutableSpi
import org.babyfish.jimmer.sql.event.*
import org.babyfish.jimmer.sql.meta.MetadataStrategy
import org.babyfish.jimmer.sql.runtime.JSqlClientImplementor
import java.sql.Connection
import java.util.ArrayList
import java.util.Collections
import java.util.LinkedHashSet
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.ConcurrentMap
import java.util.concurrent.CopyOnWriteArrayList

open class TriggersImpl(private val transaction: Boolean) : Triggers {

    private var _sqlClient: JSqlClientImplementor? = null

    private val globalEntityListeners =
        CopyOnWriteArrayList<EntityListener<ImmutableSpi>>()

    private val globalAssociationListeners =
        CopyOnWriteArrayList<AssociationListener>()

    private val entityTableListenerMultiMap: ConcurrentMap<ImmutableType, CopyOnWriteArrayList<EntityListener<ImmutableSpi>>> =
        ConcurrentHashMap()

    private val associationListenerMultiMap: ConcurrentMap<ImmutableProp, CopyOnWriteArrayList<AssociationListener>> =
        ConcurrentHashMap()

    open fun initialize(sqlClient: JSqlClientImplementor?) {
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
        if (immutableType == null) {
            globalEntityListeners.add(listener as EntityListener<ImmutableSpi>)
        } else {
            entityTableListenerMultiMap
                .computeIfAbsent(
                    immutableType
                ) { CopyOnWriteArrayList<EntityListener<ImmutableSpi>>() }
                .add(listener as EntityListener<ImmutableSpi>)
        }
    }

    override fun removeEntityListener(listener: EntityListener<*>) {
        removeEntityListener(null as ImmutableType?, listener)
    }

    override fun removeEntityListener(immutableType: ImmutableType?, listener: EntityListener<*>) {
        if (immutableType == null) {
            globalEntityListeners.remove(listener)
        } else {
            entityTableListenerMultiMap
                .computeIfAbsent(
                    immutableType
                ) { CopyOnWriteArrayList<EntityListener<ImmutableSpi>>() }
                .remove(listener)
        }
    }

    override fun addAssociationListener(listener: AssociationListener) {
        addAssociationListener(null as ImmutableProp?, listener)
    }

    override fun addAssociationListener(prop: ImmutableProp?, listener: AssociationListener) {
        if (prop != null && !prop.declaringType.isEntity) {
            throw IllegalArgumentException("\"" + prop + "\" is not declared in entity")
        }
        if (prop == null) {
            globalAssociationListeners.add(listener)
        } else {
            associationListenerMultiMap
                .computeIfAbsent(
                    prop
                ) { CopyOnWriteArrayList<AssociationListener>() }
                .add(listener)
        }
    }

    override fun removeAssociationListener(listener: AssociationListener) {
        removeAssociationListener(null as ImmutableProp?, listener)
    }

    override fun removeAssociationListener(prop: ImmutableProp?, listener: AssociationListener) {
        if (prop != null && !prop.declaringType.isEntity) {
            throw IllegalArgumentException("\"" + prop + "\" is not declared in entity")
        }
        if (prop == null) {
            globalAssociationListeners.remove(listener)
        } else {
            associationListenerMultiMap
                .computeIfAbsent(
                    prop
                ) { CopyOnWriteArrayList<AssociationListener>() }
                .remove(listener)
        }
    }

    override fun fireEntityTableChange(oldRow: Any?, newRow: Any?, con: Connection?, reason: Any?) {
        if (oldRow == null && newRow == null) {
            return
        }
        if (oldRow != null && oldRow !is ImmutableSpi) {
            throw IllegalArgumentException("oldRow must be immutable")
        }
        if (newRow != null && newRow !is ImmutableSpi) {
            throw IllegalArgumentException("newRow must be immutable")
        }
        val event = EntityEvent<ImmutableSpi>(oldRow as ImmutableSpi?, newRow as ImmutableSpi?, con, reason)
        val listeners = entityListeners(event.affectedTypes)
        var throwable: Throwable? = null
        if (listeners.isNotEmpty()) {
            for (listener in listeners) {
                throwable = fireSafely(throwable) { listener.onChange(event) }
            }
        }
        throwable = fireAssociationEventByEntityEvent(event, throwable)
        if (throwable is RuntimeException) {
            throw throwable
        }
        if (throwable != null) {
            throw throwable as Error
        }
    }

    override fun fireMiddleTableDelete(
        prop: ImmutableProp,
        sourceId: Any?,
        targetId: Any?,
        con: Connection?,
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
        con: Connection?,
        reason: Any?
    ) {
        val inverseProp = prop.opposite
        val listeners = associationListeners(prop)
        val inverseListeners = associationListeners(inverseProp)
        var throwable: Throwable? = null
        if (listeners.isNotEmpty()) {
            val e = AssociationEvent(prop, sourceId, targetId, null, con, reason)
            for (listener in listeners) {
                throwable = fireSafely(throwable) { listener.onChange(e) }
            }
        }
        if (inverseListeners.isNotEmpty()) {
            val e = AssociationEvent(inverseProp, targetId, sourceId, null, con, reason)
            for (inverseListener in inverseListeners) {
                throwable = fireSafely(throwable) { inverseListener.onChange(e) }
            }
        }
        if (throwable is RuntimeException) {
            throw throwable
        }
        if (throwable != null) {
            throw throwable as Error
        }
    }

    override fun fireMiddleTableInsert(
        prop: ImmutableProp,
        sourceId: Any?,
        targetId: Any?,
        con: Connection?,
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
        con: Connection?,
        reason: Any?
    ) {
        val inverseProp = prop.opposite
        val listeners = associationListeners(prop)
        val inverseListeners = associationListeners(inverseProp)
        var throwable: Throwable? = null
        if (listeners.isNotEmpty()) {
            val e = AssociationEvent(prop, sourceId, null, targetId, con, reason)
            for (listener in listeners) {
                throwable = fireSafely(throwable) { listener.onChange(e) }
            }
        }
        if (inverseListeners.isNotEmpty()) {
            val e = AssociationEvent(inverseProp, targetId, null, sourceId, con, reason)
            for (inverseListener in inverseListeners) {
                throwable = fireSafely(throwable) { inverseListener.onChange(e) }
            }
        }
        if (throwable is RuntimeException) {
            throw throwable
        }
        if (throwable != null) {
            throw throwable as Error
        }
    }

    override fun fireEntityEvict(type: ImmutableType, sourceId: Any?, con: Connection?, reason: Any?) {
        val ctx = EvictContext.get()
        if (ctx != null && !ctx.add(type, sourceId)) {
            return
        }
        val listeners = entityListeners(type)
        if (listeners.isNotEmpty()) {
            var throwable: Throwable? = null
            val e = EntityEvent.evict<ImmutableSpi>(type, sourceId, con, reason)
            for (listener in listeners) {
                throwable = fireSafely(throwable) { listener.onChange(e) }
            }
            throwable = fireAssociationEventByEntityEvent(e, throwable)
            if (throwable is RuntimeException) {
                throw throwable
            }
            if (throwable != null) {
                throw throwable as Error
            }
        }
    }

    override fun fireAssociationEvict(prop: ImmutableProp, sourceId: Any?, con: Connection?, reason: Any?) {
        val ctx = EvictContext.get()
        if (ctx != null && !ctx.add(prop, sourceId)) {
            return
        }
        val listeners = associationListeners(prop)
        if (listeners.isNotEmpty()) {
            var throwable: Throwable? = null
            val e = AssociationEvent(prop, sourceId, con, reason)
            for (listener in listeners) {
                throwable = fireSafely(throwable) { listener.onChange(e) }
            }
            if (throwable is RuntimeException) {
                throw throwable
            }
            if (throwable != null) {
                throw throwable as Error
            }
        }
    }

    private fun entityListeners(type: ImmutableType): List<EntityListener<ImmutableSpi>> =
        entityListeners(Collections.singleton(type))

    private fun entityListeners(types: Collection<ImmutableType>): List<EntityListener<ImmutableSpi>> {
        val listeners = ArrayList(globalEntityListeners)
        val allTypes = LinkedHashSet<ImmutableType>()
        for (type in types) {
            allTypes.addAll(type.allTypes)
        }
        for (type in allTypes) {
            val list = entityTableListenerMultiMap[type]
            if (list != null) {
                listeners.addAll(list)
            }
        }
        return listeners
    }

    private fun associationListeners(prop: ImmutableProp?): List<AssociationListener> {
        if (prop == null) {
            return Collections.emptyList()
        }
        val listeners = ArrayList(globalAssociationListeners)
        val list = associationListenerMultiMap[prop]
        if (list != null) {
            listeners.addAll(list)
        }
        return listeners
    }

    override val isTransaction: Boolean
        get() = transaction

    private fun fireAssociationEventByEntityEvent(event: EntityEvent<*>, throwable: Throwable?): Throwable? {
        var result = throwable
        if (!event.isEvict) {
            val props = LinkedHashSet<ImmutableProp>()
            for (affectedType in event.affectedTypes) {
                if (affectedType.isEntity) {
                    props.addAll(affectedType.props.values)
                }
            }
            for (prop in props) {
                if (prop.isColumnDefinition && prop.isAssociation(TargetLevel.PERSISTENT)) {
                    val changedRef: ChangedRef<Any?>? = event.getChangedRef<Any?>(prop)
                    if (changedRef != null) {
                        val fkRef = changedRef.toIdRef<Any?>()
                        val childId = event.id
                        val oldFk = fkRef.oldValue
                        val newFk = fkRef.newValue
                        val con = event.connection
                        val reason = event.reason
                        val inverseProp = prop.opposite
                        val listeners = associationListeners(prop)
                        val inverseListeners = associationListeners(inverseProp)
                        if (listeners.isNotEmpty()) {
                            val e = AssociationEvent(prop, childId, oldFk, newFk, con, reason)
                            for (listener in listeners) {
                                result = fireSafely(result) { listener.onChange(e) }
                            }
                        }
                        if (inverseListeners.isNotEmpty()) {
                            if (oldFk != null) {
                                val e = AssociationEvent(inverseProp, oldFk, childId, null, con, reason)
                                for (inverseListener in inverseListeners) {
                                    result = fireSafely(result) { inverseListener.onChange(e) }
                                }
                            }
                            if (newFk != null) {
                                val e = AssociationEvent(inverseProp, newFk, null, childId, con, reason)
                                for (inverseListener in inverseListeners) {
                                    result = fireSafely(result) { inverseListener.onChange(e) }
                                }
                            }
                        }
                    }
                }
            }
        }
        val metadataStrategy: MetadataStrategy = sqlClient().metadataStrategy
        val thisType = event.immutableType
        for (backProp in sqlClient().entityManager.getAllBackProps(thisType)) {
            if (!backProp.isAssociation(TargetLevel.PERSISTENT)) {
                continue
            }
            val ctx = EvictContext.get()
            if (ctx != null && !ctx.isAllowed(backProp)) {
                continue
            }
            if (!event.isEvict && backProp.isTargetForeignKeyReal(metadataStrategy)) {
                continue
            }
            if (!event.isEvict) {
                val mappedBy = backProp.mappedBy
                if (mappedBy != null && mappedBy.isTargetForeignKeyReal(metadataStrategy)) {
                    continue
                }
            }
            val backRefIds = BackRefIds.findBackRefIds(sqlClient(), backProp, event.id, event.connection)
            for (backRefId in backRefIds) {
                try {
                    fireAssociationEvict(backProp, backRefId, event.connection)
                } catch (ex: RuntimeException) {
                    if (result == null) {
                        result = ex
                    }
                } catch (ex: Error) {
                    if (result == null) {
                        result = ex
                    }
                }
            }
        }
        return result
    }

    private fun sqlClient(): JSqlClientImplementor {
        val sqlClient = this._sqlClient
            ?: throw IllegalStateException(
                "The triggers are not ready because the initialization of sqlClient is 'MANUAL' " +
                    "but the sqlClient is not initialized"
            )
        return sqlClient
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
