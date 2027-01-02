package org.babyfish.jimmer.meta

/**
 * Platform-independent immutable type metadata contract shared by JVM and native code.
 */
expect interface ImmutableType {

    val isEntity: Boolean

    val isInstantiable: Boolean

    val isMappedSuperclass: Boolean

    val isEmbeddable: Boolean

    val immutableAnnotation: Annotation?

    val idProp: ImmutableProp

    val versionProp: ImmutableProp?

    val declaredProps: Map<String, ImmutableProp>

    val props: Map<String, ImmutableProp>

    val superTypes: Set<ImmutableType>

    val allTypes: Set<ImmutableType>

    val directDerivedTypes: Set<ImmutableType>

    val allDerivedTypes: Set<ImmutableType>
}

fun ImmutableType.hasDerivedTypes(): Boolean =
    directDerivedTypes.isNotEmpty()

fun ImmutableType.isAssignableFrom(type: ImmutableType): Boolean =
    this === type || type.allTypes.contains(this)

fun ImmutableType.getProp(name: String): ImmutableProp =
    props[name] ?: throw IllegalArgumentException("No property '$name' in $this")

fun ImmutableType.getProp(id: PropId): ImmutableProp {
    val index = id.asIndex()
    if (index >= 0) {
        return props.values.firstOrNull { it.id.asIndex() == index }
            ?: throw IllegalArgumentException("No property index '$index' in $this")
    }
    return getProp(id.asName())
}
