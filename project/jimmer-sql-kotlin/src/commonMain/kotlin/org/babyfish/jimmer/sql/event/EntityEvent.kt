package org.babyfish.jimmer.sql.event

import kotlin.jvm.JvmName

import org.babyfish.jimmer.Draft
import org.babyfish.jimmer.lang.Ref
import org.babyfish.jimmer.meta.*
import org.babyfish.jimmer.compat.immutableObjectIsLogicalDeleted
import org.babyfish.jimmer.meta.immutablePropIsColumnDefinition
import org.babyfish.jimmer.runtime.ImmutableSpi
import org.babyfish.jimmer.sql.runtime.SqlConnection

open class EntityEvent<E> : DatabaseEvent {

    private val _id: Any
    private val _immutableType: ImmutableType
    private val _affectedTypes: Set<ImmutableType>
    private val _oldEntity: E?
    private val _newEntity: E?
    private val _oldLogicalDeleted: Boolean
    private val _newLogicalDeleted: Boolean
    private val _con: SqlConnection?
    private val _reason: Any?
    private var _type: Type? = null

    private constructor(immutableType: ImmutableType?, id: Any?, con: SqlConnection?, reason: Any?) {
        val nonNullId = requireNotNull(id) { "id cannot be null" }
        val nonNullType = requireNotNull(immutableType) { "immutable type cannot be null" }
        this._id = nonNullId
        this._immutableType = nonNullType
        this._affectedTypes = setOf(nonNullType)
        this._oldEntity = null
        this._newEntity = null
        this._oldLogicalDeleted = false
        this._newLogicalDeleted = false
        this._con = con
        this._reason = reason
    }

    constructor(oldEntity: E?, newEntity: E?, con: SqlConnection?, reason: Any?) {
        if (oldEntity == null && newEntity == null) {
            throw IllegalArgumentException("Both `oldEntity` and `newEntity` are null")
        }
        if (oldEntity != null) {
            if (oldEntity !is ImmutableSpi) {
                throw IllegalArgumentException("oldEntity is not immutable object")
            }
            if (oldEntity is Draft) {
                throw IllegalArgumentException("oldEntity cannot be draft")
            }
        }
        if (newEntity != null) {
            if (newEntity !is ImmutableSpi) {
                throw IllegalArgumentException("newEntity is not immutable object")
            }
            if (newEntity is Draft) {
                throw IllegalArgumentException("newEntity cannot be draft")
            }
        }
        val oe = oldEntity as ImmutableSpi?
        val ne = newEntity as ImmutableSpi?
        val oldType = oe?.__type()
        val newType = ne?.__type()
        val immutableType: ImmutableType = if (oe != null && ne != null) {
            commonType(oldType!!, newType!!)
                ?: throw IllegalArgumentException("oldEntity and newEntity must belong to same inheritance hierarchy")
        } else if (oe != null) {
            oldType!!
        } else {
            newType!!
        }
        this._immutableType = immutableType
        this._affectedTypes = affectedTypesOf(oldType, newType)
        this._oldLogicalDeleted = immutableObjectIsLogicalDeleted(oldEntity)
        this._newLogicalDeleted = immutableObjectIsLogicalDeleted(newEntity)
        val idPropId = immutableType.idProp.id
        var oldId: Any? = null
        if (oe != null && oe.__isLoaded(idPropId)) {
            oldId = oe.__get(idPropId)
        }
        var newId: Any? = null
        if (ne != null && ne.__isLoaded(idPropId)) {
            newId = ne.__get(idPropId)
        }
        if (oldId == null && newId == null) {
            throw IllegalStateException("Id is not specified")
        }
        if (oldId != null && newId != null) {
            if (oldId != newId) {
                throw IllegalStateException("Conflict ids in old entity and new entity")
            }
        }
        this._id = oldId ?: newId!!
        this._oldEntity = oldEntity
        this._newEntity = newEntity
        this._con = con
        this._reason = reason
    }

    /**
     * Get the old entity no matter it is logically deleted or not
     *
     * This method is not supported by evict event by throwing IllegalStateException
     *
     * @return The old entity
     * @exception IllegalStateException The current event is an evict event
     */
    open val oldEntity: E?
        get() {
            validateState()
            return if (_oldLogicalDeleted) null else _oldEntity
        }

    /**
     * Get the new entity no matter it is logically deleted or not
     *
     * This method is not supported by evict event by throwing IllegalStateException
     *
     * @return The new entity
     * @exception IllegalStateException The current event is an evict event
     */
    open val newEntity: E?
        get() {
            validateState()
            return if (_newLogicalDeleted) null else _newEntity
        }

    open val id: Any
        get() = this._id

    override fun isChanged(prop: ImmutableProp): Boolean {
        if (!isPropAvailable(prop)) {
            return false
        }
        return getChangedRef<Any?>(prop) != null
    }

    override fun isChanged(prop: TypedProp<*, *>): Boolean =
        isChanged(prop.unwrap())

    override val connection: SqlConnection?
        get() = _con

    override val reason: Any?
        get() = this._reason

    @get:JvmName("immutableType")
    val immutableType: ImmutableType
        get() = _immutableType

    fun getImmutableType(): ImmutableType = _immutableType

    open val affectedTypes: Set<ImmutableType>
        get() = _affectedTypes

    open val type: Type
        get() {
            val cached = _type
            if (cached != null) return cached
            val computed = getType0()
            _type = computed
            return computed
        }

    private fun getType0(): Type {
        val oe = _oldEntity
        val ne = _newEntity
        if (oe == null && ne == null) {
            return Type.EVICT
        }
        if (oe == null) {
            return Type.INSERT
        }
        if (ne == null) {
            return Type.DELETE
        }
        if (_oldLogicalDeleted && !_newLogicalDeleted) {
            return Type.LOGICAL_INSERTED
        }
        if (!_oldLogicalDeleted && _newLogicalDeleted) {
            return Type.LOGICAL_DELETED
        }
        return Type.UPDATE
    }

    /**
     * Is the current event an evict event which does not support
     * - [getOldEntity]
     * - [getNewEntity]
     * - [getChangedRef]
     * - [getUnchangedRef]
     * - [getUnchangedValue]
     * @return Is the current event an evict event
     */
    override val isEvict: Boolean
        get() = _oldEntity == null && _newEntity == null

    private fun validateState() {
        if (_oldEntity == null && _newEntity == null) {
            throw IllegalStateException("Cannot get information except id and immutable type because the event type is `EVICT`")
        }
    }

    /**
     * Get the unchanged ref of specified property
     *
     * This method is not supported by evict event by throwing IllegalStateException
     *
     * If old/new entity is not null but is logically deleted, old/new entity will be considered as null
     *
     * @param prop The specified property
     * @param T The return type of specified property
     * @return If the value of specified property is NOT changed,
     * return a ref object which is the wrapper of unchanged value;
     * otherwise, return null.
     * @exception IllegalStateException The current event type is EVICT
     * @exception IllegalArgumentException The declaring type of
     * specified property is not assignable from the entity type
     * of current event object
     */
    @Suppress("UNCHECKED_CAST")
    open fun <T> getUnchangedRef(prop: ImmutableProp): Ref<T>? {
        validateProp(prop)
        if (!immutablePropIsColumnDefinition(prop)) {
            throw IllegalArgumentException(
                "Cannot get the unchanged the value of \"" +
                    prop +
                    "\" " +
                    "because it is not a property mapped by database columns"
            )
        }
        val propId = prop.id
        val oe = oldEntity as ImmutableSpi?
        var ne = newEntity as ImmutableSpi?
        if (immutableObjectIsLogicalDeleted(ne)) {
            ne = null
        }
        val oldLoaded = isLoaded(oe, prop)
        val newLoaded = isLoaded(ne, prop)
        if (!oldLoaded && !newLoaded) {
            throw IllegalStateException(
                "Cannot get the unchanged the value of \"" +
                    prop +
                    "\" " +
                    "from neither oldEntity nor newEntity"
            )
        }
        if (!oldLoaded) {
            return Ref.of(ne!!.__get(propId) as T)
        }
        if (!newLoaded) {
            return Ref.of(oe!!.__get(propId) as T)
        }
        val oldValue = oe!!.__get(propId) as T
        val newValue = ne!!.__get(propId) as T
        if (valueEqual(prop, oldValue, newValue)) {
            return Ref.of(oldValue)
        }
        return null
    }

    /**
     * Get the unchanged ref of specified property
     *
     * This method is not supported by evict event by throwing IllegalStateException
     *
     * If old/new entity is not null but is logically deleted, old/new entity will be considered as null
     *
     * @param prop The specified property
     * @param T The return type of specified property
     * @return If the value of specified property is NOT changed,
     * return a ref object which is the wrapper of unchanged value;
     * otherwise, return null.
     * @exception IllegalStateException The current event type is EVICT
     * @exception IllegalArgumentException The declaring type of
     * specified property is not assignable from the entity type
     * of current event object
     */
    open fun <T> getUnchangedRef(prop: TypedProp.Single<*, T>): Ref<T>? =
        getUnchangedRef(prop.unwrap())

    /**
     * Get the changed ref of specified property
     *
     * This method is not supported by evict event by throwing IllegalStateException
     *
     * If old/new entity is not null but is logically deleted, old/new entity will be considered as null
     *
     * @param prop The specified property
     * @param T The return type of specified property
     * @return If the value of specified property is NOT changed,
     * return a changed ref object which is a wrapper of
     * both old value and new value;
     * otherwise, return null.
     * @exception IllegalStateException The current event type is EVICT
     * @exception IllegalArgumentException The declaring type of
     * specified property is not assignable from the entity type
     * of current event object
     */
    @Suppress("UNCHECKED_CAST")
    open fun <T> getChangedRef(prop: ImmutableProp): ChangedRef<T>? {
        validateProp(prop)
        if (!immutablePropIsColumnDefinition(prop)) {
            throw IllegalArgumentException(
                "Cannot get the unchanged the value of \"" +
                    prop +
                    "\" " +
                    "because it is not a property mapped by database columns"
            )
        }
        val propId = prop.id
        var oe = _oldEntity as ImmutableSpi?
        if (immutableObjectIsLogicalDeleted(oe)) {
            oe = null
        }
        var ne = _newEntity as ImmutableSpi?
        if (immutableObjectIsLogicalDeleted(ne)) {
            ne = null
        }
        if (oe == null && ne == null) {
            return null
        }
        if (oe == null) {
            if (!isLoaded(ne, prop)) {
                return null
            }
            val newValue = ne!!.__get(propId) as T
            if (newValue == null) {
                return null
            }
            return ChangedRef<T>(null, newValue)
        } else if (ne == null) {
            if (!isLoaded(oe, prop)) {
                return null
            }
            val oldValue = oe.__get(propId) as T
            if (oldValue == null) {
                return null
            }
            return ChangedRef<T>(oldValue, null)
        } else {
            val oldCompatible = isCompatible(oe, prop)
            val newCompatible = isCompatible(ne, prop)
            val oldLoaded = oldCompatible && oe.__isLoaded(propId)
            val newLoaded = newCompatible && ne.__isLoaded(propId)
            if (oldCompatible && newCompatible && (!oldLoaded || !newLoaded)) {
                return null
            }
            if (!oldLoaded && !newLoaded) {
                return null
            }
            val oldValue = if (oldLoaded) oe.__get(propId) as T? else null
            val newValue = if (newLoaded) ne.__get(propId) as T? else null
            if (valueEqual(prop, oldValue, newValue)) {
                return null
            }
            return ChangedRef<T>(oldValue, newValue)
        }
    }

    /**
     * Get the changed ref of specified property
     *
     * This method is not supported by evict event by throwing IllegalStateException
     *
     * If old/new entity is not null but is logically deleted, old/new entity will be considered as null
     *
     * @param prop The specified property
     * @param T The return type of specified property
     * @return If the value of specified property is NOT changed,
     * return a changed ref object which is a wrapper of
     * both old value and new value;
     * otherwise, return null.
     * @exception IllegalStateException The current event type is EVICT
     * @exception IllegalArgumentException The declaring type of
     * specified property is not assignable from the entity type
     * of current event object
     */
    open fun <T> getChangedRef(prop: TypedProp.Single<*, T>): ChangedRef<T>? =
        getChangedRef(prop.unwrap())

    /**
     * Get the value of specified property if it is not changed.
     *
     * This method is not supported by evict event by throwing IllegalStateException
     *
     * If old/new entity is not null but is logically deleted, old/new entity will be considered as null
     *
     * @param prop The specified property
     * @param T The return type of returned property
     * @return The unchanged value of specified property
     * @exception IllegalStateException The current event type is EVICT
     * @exception IllegalArgumentException
     * - The declaring type of
     *   specified property is not assignable from the entity type
     *   of current event object
     * - The value of specified property is changed
     */
    @Suppress("UNCHECKED_CAST")
    open fun <T> getUnchangedValue(prop: ImmutableProp): T {
        val ref = getUnchangedRef<T>(prop)
            ?: throw IllegalArgumentException(
                "Cannot get unchanged value of \"" +
                    prop +
                    "\", because the value of it is changed"
            )
        return ref.value as T
    }

    /**
     * Get the value of specified property if it is not changed.
     *
     * This method is not supported by evict event by throwing IllegalStateException
     *
     * If old/new entity is not null but is logically deleted, old/new entity will be considered as null
     *
     * @param prop The specified property
     * @param T The return type of returned property
     * @return The unchanged value of specified property
     * @exception IllegalStateException The current event type is EVICT
     * @exception IllegalArgumentException
     * - The declaring type of
     *   specified property is not assignable from the entity type
     *   of current event object
     * - The value of specified property is changed
     */
    open fun <T> getUnchangedValue(prop: TypedProp.Single<*, T>): T =
        getUnchangedValue(prop.unwrap())

    private fun validateProp(prop: ImmutableProp) {
        validateState()
        if (!isPropAvailable(prop)) {
            throw IllegalArgumentException(
                "The argument `prop` cannot be \"" +
                    prop +
                    "\", it declaring type \"" +
                    prop.declaringType +
                    "\" is not assignable from any current type \"" +
                    _affectedTypes +
                    "\""
            )
        }
    }

    private fun isPropAvailable(prop: ImmutableProp): Boolean {
        for (type in _affectedTypes) {
            if (prop.declaringType.isAssignableFrom(type)) {
                return true
            }
        }
        return false
    }

    private fun isLoaded(spi: ImmutableSpi?, prop: ImmutableProp): Boolean =
        spi != null && isCompatible(spi, prop) && spi.__isLoaded(prop.id)

    private fun isCompatible(spi: ImmutableSpi?, prop: ImmutableProp): Boolean =
        spi != null && prop.declaringType.isAssignableFrom(spi.__type())

    @Suppress("UNCHECKED_CAST")
    private fun valueEqual(prop: ImmutableProp, a: Any?, b: Any?): Boolean {
        if (!prop.isReference(TargetLevel.PERSISTENT)) {
            return a == b
        }
        if (a === b) {
            return true
        }
        if (a == null || b == null) {
            return false
        }
        val targetIdPropId = prop.targetType.idProp.id
        val targetId1 = (a as ImmutableSpi).__get(targetIdPropId)
        val targetId2 = (b as ImmutableSpi).__get(targetIdPropId)
        return targetId1 == targetId2
    }

    override fun hashCode(): Int =
        listOf(_oldEntity, _newEntity, _reason).hashCode()

    override fun equals(other: Any?): Boolean {
        if (this === other) return true
        if (other == null || this::class != other::class) return false
        other as EntityEvent<*>
        return _oldEntity == other._oldEntity &&
            _newEntity == other._newEntity &&
            _reason == other._reason
    }

    override fun toString(): String {
        if (_oldEntity == null && _newEntity == null) {
            return "EntityEvent{" +
                "id=" + _id +
                ", immutableType=" + _immutableType +
                ", con=" + _con +
                ", reason=" + _reason +
                '}'
        }
        val type = type
        if (type == Type.LOGICAL_INSERTED || type == Type.LOGICAL_DELETED) {
            return "Event{" +
                "type=" + type +
                ", oldEntity=" + _oldEntity +
                ", newEntity=" + _newEntity +
                ", reason=" + _reason +
                '}'
        }
        return "Event{" +
            "oldEntity=" + _oldEntity +
            ", newEntity=" + _newEntity +
            ", reason=" + _reason +
            '}'
    }

    enum class Type {
        EVICT,
        INSERT,
        DELETE,
        LOGICAL_INSERTED,
        LOGICAL_DELETED,
        UPDATE,
    }

    companion object {

        /**
         * Create an evict event which does not support
         * - [getOldEntity]
         * - [getNewEntity]
         * - [getChangedRef]
         * - [getUnchangedRef]
         * - [getUnchangedValue]
         * @param immutableType
         * @param id
         * @param con
         * @param reason
         * @return
         * @param E
         */
        fun <E> evict(immutableType: ImmutableType?, id: Any?, con: SqlConnection?, reason: Any?): EntityEvent<E> =
            EntityEvent<E>(immutableType, id, con, reason)

        private fun commonType(oldType: ImmutableType, newType: ImmutableType): ImmutableType? {
            for (type in oldType.allTypes) {
                if (type.isAssignableFrom(newType)) {
                    return type
                }
            }
            return null
        }

        private fun affectedTypesOf(oldType: ImmutableType?, newType: ImmutableType?): Set<ImmutableType> {
            val types = linkedSetOf<ImmutableType>()
            if (oldType != null) {
                types.addAll(oldType.allTypes)
            }
            if (newType != null) {
                types.addAll(newType.allTypes)
            }
            return types
        }
    }
}
