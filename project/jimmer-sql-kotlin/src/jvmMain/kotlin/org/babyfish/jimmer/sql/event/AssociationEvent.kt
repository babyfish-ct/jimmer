package org.babyfish.jimmer.sql.event

import org.babyfish.jimmer.impl.util.Classes
import org.babyfish.jimmer.meta.EmbeddedLevel
import org.babyfish.jimmer.meta.ImmutableProp
import org.babyfish.jimmer.meta.TargetLevel
import org.babyfish.jimmer.meta.TypedProp
import java.sql.Connection
import java.util.Objects

open class AssociationEvent : DatabaseEvent {

    private val _prop: ImmutableProp
    private val _sourceId: Any
    private val _detachedTargetId: Any?
    private val _attachedTargetId: Any?
    private val _con: Connection?
    private val _reason: Any?

    constructor(
        prop: ImmutableProp?,
        sourceId: Any?,
        con: Connection?,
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
        con: Connection?,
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
                targetIdProp.targetType.javaClass.isAssignableFrom(detachedTargetId.javaClass)
            else -> Classes.matches(targetIdProp.elementClass, detachedTargetId.javaClass)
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
                targetIdProp.targetType.javaClass.isAssignableFrom(attachedTargetId.javaClass)
            else -> Classes.matches(targetIdProp.elementClass, attachedTargetId.javaClass)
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
                validId = idProp.targetType.javaClass.isAssignableFrom(sourceId.javaClass)
            } else if (Classes.matches(idProp.elementClass, sourceId.javaClass)) {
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

    override val connection: Connection?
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
        Objects.hash(_prop, _sourceId, _detachedTargetId, _attachedTargetId, _reason)

    override fun equals(other: Any?): Boolean {
        if (this === other) return true
        if (other == null || javaClass != other.javaClass) return false
        other as AssociationEvent
        return _prop == other._prop &&
            _sourceId == other._sourceId &&
            Objects.equals(_detachedTargetId, other._detachedTargetId) &&
            Objects.equals(_attachedTargetId, other._attachedTargetId) &&
            Objects.equals(_reason, other._reason)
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
