package org.babyfish.jimmer.meta

expect interface ImmutableProp {

    val id: PropId

    val name: String

    val mappedBy: ImmutableProp?

    val isMiddleTableDefinition: Boolean

    val declaringType: ImmutableType

    val category: ImmutablePropCategory

    val targetType: ImmutableType
}

fun ImmutableProp.isAssociation(level: TargetLevel): Boolean =
    isReference(level)


fun ImmutableProp.isReference(level: TargetLevel): Boolean =
    category == ImmutablePropCategory.REFERENCE ||
        (category == ImmutablePropCategory.REFERENCE_LIST && level != TargetLevel.OBJECT)

fun ImmutableProp.isEmbedded(level: EmbeddedLevel): Boolean =
    immutablePropIsEmbedded(this, level)
