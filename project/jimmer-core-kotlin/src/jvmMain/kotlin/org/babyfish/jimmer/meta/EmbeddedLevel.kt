package org.babyfish.jimmer.meta

enum class EmbeddedLevel(
    private val hasScalarValue: Boolean,
    private val hasReferenceValue: Boolean
) {
    SCALAR(true, false),
    REFERENCE(false, true),
    BOTH(true, true);

    fun hasScalar(): Boolean = hasScalarValue

    fun hasReference(): Boolean = hasReferenceValue
}
