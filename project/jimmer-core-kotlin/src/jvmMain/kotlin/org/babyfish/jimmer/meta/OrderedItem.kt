package org.babyfish.jimmer.meta

import java.util.Objects

open class OrderedItem(
    open val prop: ImmutableProp,
    open val isDesc: Boolean,
    open val nullsOrder: NullOrderMode
) {

    override fun equals(other: Any?): Boolean {
        if (this === other) return true
        if (other == null || javaClass != other.javaClass) return false
        other as OrderedItem
        return isDesc == other.isDesc && prop == other.prop
    }

    override fun hashCode(): Int = Objects.hash(prop, isDesc)

    override fun toString(): String = "OrderedItem{prop=$prop, desc=$isDesc}"
}
