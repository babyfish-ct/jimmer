package org.babyfish.jimmer.sql.event

import org.babyfish.jimmer.meta.ImmutableType
import org.babyfish.jimmer.runtime.ImmutableSpi
import org.babyfish.jimmer.sql.compat.PlatformObjects

open class ChangedRef<T>(
    open val oldValue: T?,
    open val newValue: T?
) {

    @Suppress("UNCHECKED_CAST")
    open fun <X> toIdRef(): ChangedRef<X> {
        val old = oldValue
        val new = newValue
        val type: ImmutableType = when {
            old is ImmutableSpi -> old.__type()
            new is ImmutableSpi -> new.__type()
            else -> throw IllegalStateException("The current `ChangedRef` is not object pair")
        }
        val idPropId = type.idProp.id
        return ChangedRef<X>(
            if (old != null) (old as ImmutableSpi).__get(idPropId) as X else null,
            if (new != null) (new as ImmutableSpi).__get(idPropId) as X else null
        )
    }

    override fun equals(other: Any?): Boolean {
        if (this === other) return true
        if (other == null || other::class != this::class) return false
        other as ChangedRef<*>
        return oldValue == other.oldValue && newValue == other.newValue
    }

    override fun hashCode(): Int =
        PlatformObjects.hash(oldValue, newValue)

    override fun toString(): String =
        "ChangedRef{" +
            "oldValue=" + oldValue +
            ", newValue=" + newValue +
            '}'
}
