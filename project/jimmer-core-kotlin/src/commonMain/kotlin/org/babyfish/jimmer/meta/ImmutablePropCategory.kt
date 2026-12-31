package org.babyfish.jimmer.meta

enum class ImmutablePropCategory(
    private val association: Boolean,
    private val list: Boolean
) {
    SCALAR(false, false),
    SCALAR_LIST(false, true),
    REFERENCE(true, false),
    REFERENCE_LIST(true, true);

    val isAssociation: Boolean
        get() = association

    val isList: Boolean
        get() = list
}
