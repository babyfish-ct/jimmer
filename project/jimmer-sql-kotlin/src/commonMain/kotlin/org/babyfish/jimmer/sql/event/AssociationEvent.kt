package org.babyfish.jimmer.sql.event

import org.babyfish.jimmer.compat.platformClassMatches
import org.babyfish.jimmer.compat.platformClassOf
import org.babyfish.jimmer.meta.EmbeddedLevel
import org.babyfish.jimmer.meta.isAssociation
import org.babyfish.jimmer.meta.isEmbedded
import org.babyfish.jimmer.meta.immutablePropElementClass
import org.babyfish.jimmer.meta.immutableTypeJClass
import org.babyfish.jimmer.sql.runtime.SqlConnection
import org.babyfish.jimmer.meta.ImmutableProp
import org.babyfish.jimmer.meta.TargetLevel
import org.babyfish.jimmer.meta.TypedProp

open class AssociationEvent : DatabaseEvent {

    private val _prop: ImmutableProp
    private val _sourceId: Any
    private val _detachedTargetId: Any?
    private val _attachedTargetId: Any?
    private val _con: SqlConnection?
    private val _reason: Any?

    constructor(
        prop: ImmutableProp?,
        sourceId: Any?,
        con: SqlConnection?,
        reason: Any?
    ) {
        val (p, s) = validateConstructorArgs(prop, sourceId)
        this._prop = p
        this._sourceId = s
        this._detachedTargetId = null
        this._attachedTargetId = null
        this._con = con
        this._reason = reason
    }

    constructor(
        prop: ImmutableProp?,
        sourceId: Any?,
        detachedTargetId: Any?,
        attachedTargetId: Any?,
        con: SqlConnection?,
        reason: Any?
    ) {
        val (p, s) = validateConstructorArgs(prop, sourceId)
        if (detachedTargetId == null && attachedTargetId == null) {
            throw IllegalArgumentException(
                "Both `detachedTargetId` and `attachedTargetId` is null, this is not allowed"
            )
        }
        val targetIdProp = p.targetType.idProp

        val validDetachedTargetId = when {
            detachedTargetId == null -> true
            targetIdProp.isEmbedded(EmbeddedLevel.SCALAR) ->
                immutableTypeJClass(targetIdProp.targetType).isAssignableFrom(platformClassOf(detachedTargetId::class))
            else -> platformClassMatches(immutablePropElementClass(targetIdProp), platformClassOf(detachedTargetId::class))
        }
        if (!validDetachedTargetId) {
            throw IllegalArgumentException(
                "The type of detachedTargetId \"" +
                    s +
                    "\" does not match the type of \"" +
                    p.targetType.idProp +
                    "\""
            )
        }

        val validAttachedTargetId = when {
            attachedTargetId == null -> true
            targetIdProp.isEmbedded(EmbeddedLevel.SCALAR) ->
                immutableTypeJClass(targetIdProp.targetType).isAssignableFrom(platformClassOf(attachedTargetId::class))
            else -> platformClassMatches(immutablePropElementClass(targetIdProp), platformClassOf(attachedTargetId::class))
        }
        if (!validAttachedTargetId) {
            throw IllegalArgumentException(
                "The type of attachedTargetId \"" +
                    s +
                    "\" does not match the type of \"" +
                    p.targetType.idProp +
                    "\""
            )
        }

        this._prop = p
        this._sourceId = s
        this._detachedTargetId = detachedTargetId
        this._attachedTargetId = attachedTargetId
        this._con = con
        this._reason = reason
    }

    private fun validateConstructorArgs(prop: ImmutableProp?, sourceId: Any?): Pair<ImmutableProp, Any> {
        if (prop == null) {
            throw IllegalArgumentException("prop cannot be null")
        }
        if (!prop.isAssociation(TargetLevel.PERSISTENT)) {
            throw IllegalArgumentException("prop must be persistent association")
        }
        val idProp = prop.declaringType.idProp
        var validId = false
        if (sourceId != null) {
            if (idProp.isEmbedded(EmbeddedLevel.SCALAR)) {
                validId = immutableTypeJClass(idProp.targetType).isAssignableFrom(platformClassOf(sourceId::class))
            } else if (platformClassMatches(immutablePropElementClass(idProp), platformClassOf(sourceId::class))) {
                validId = true
            }
        }
        if (!validId) {
            throw IllegalArgumentException(
                "The type of sourceId \"" +
                    sourceId +
                    "\" does not match the type of \"" +
                    idProp +
                    "\""
            )
        }
        return prop to sourceId!!
    }

    open val immutableProp: ImmutableProp
        get() = _prop

    open val sourceId: Any
        get() = _sourceId

    open val detachedTargetId: Any?
        get() {
            validateTarget()
            return _detachedTargetId
        }

    open val attachedTargetId: Any?
        get() {
            validateTarget()
            return _attachedTargetId
        }

    override fun isChanged(prop: ImmutableProp): Boolean =
        this._prop === prop

    override fun isChanged(prop: TypedProp<*, *>): Boolean =
        isChanged(prop.unwrap())

    override val connection: SqlConnection?
        get() = _con

    override val reason: Any?
        get() = _reason

    open val type: Type
        get() {
            val dtId = _detachedTargetId
            val atId = _attachedTargetId
            return when {
                dtId == null && atId == null -> Type.EVICT
                dtId == null -> Type.ATTACH
                atId == null -> Type.DETACH
                else -> Type.REPLACE
            }
        }

    override val isEvict: Boolean
        get() = _detachedTargetId == null && _attachedTargetId == null

    private fun validateTarget() {
        if (_detachedTargetId == null && _attachedTargetId == null) {
            throw IllegalStateException("Cannot get target id because the event type is `EVICT`")
        }
    }

    override fun hashCode(): Int =
        listOf(_prop, _sourceId, _detachedTargetId, _attachedTargetId, _reason).hashCode()

    override fun equals(other: Any?): Boolean {
        if (this === other) return true
        if (other == null || this::class != other::class) return false
        other as AssociationEvent
        return _prop == other._prop &&
            _sourceId == other._sourceId &&
            _detachedTargetId == other._detachedTargetId &&
            _attachedTargetId == other._attachedTargetId &&
            _reason == other._reason
    }

    override fun toString(): String =
        "AssociationEvent{" +
            "prop=" + _prop +
            ", sourceId=" + _sourceId +
            ", detachedTargetId=" + _detachedTargetId +
            ", attachedTargetId=" + _attachedTargetId +
            ", reason=" + _reason +
            '}'

    enum class Type {
        EVICT,
        ATTACH,
        DETACH,
        REPLACE,
    }
}
