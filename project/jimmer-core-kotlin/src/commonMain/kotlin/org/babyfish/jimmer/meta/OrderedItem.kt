package org.babyfish.jimmer.meta


open class OrderedItem(
    open val prop: ImmutableProp,
    open val isDesc: Boolean,
    open val nullsOrder: NullOrderMode
) {

    override fun equals(other: Any?): Boolean {
        if (this === other) return true
        if (other == null || this::class != other::class) return false
        other as OrderedItem
        return isDesc == other.isDesc && prop == other.prop
    }

    override fun hashCode(): Int = prop.hashCode() * 31 + isDesc.hashCode()

    override fun toString(): String = "OrderedItem{prop=$prop, desc=$isDesc}"
}
