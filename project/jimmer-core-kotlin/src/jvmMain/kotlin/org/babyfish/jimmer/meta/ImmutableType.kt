package org.babyfish.jimmer.meta

import kotlin.reflect.KClass
import org.babyfish.jimmer.Draft
import org.babyfish.jimmer.meta.impl.Metadata
import org.babyfish.jimmer.runtime.DraftContext
import org.babyfish.jimmer.sql.meta.MetadataStrategy
import java.util.function.BiFunction

actual interface ImmutableType {

    val javaClass: Class<*>

    val isKotlinClass: Boolean

    actual val isEntity: Boolean

    actual val isInstantiable: Boolean

    actual val isMappedSuperclass: Boolean

    actual val isEmbeddable: Boolean

    actual val immutableAnnotation: Annotation?

    fun isAssignableFrom(type: ImmutableType): Boolean

    val primarySuperType: ImmutableType?

    actual val superTypes: Set<ImmutableType>

    actual val allTypes: Set<ImmutableType>

    val inheritanceRoot: ImmutableType?

    val inheritanceInfo: InheritanceInfo?

    actual val directDerivedTypes: Set<ImmutableType>

    actual val allDerivedTypes: Set<ImmutableType>

    fun hasDerivedTypes(): Boolean = directDerivedTypes.isNotEmpty()

    val discriminatorValue: String?

    val draftFactory: BiFunction<DraftContext, Any?, Draft>

    actual val declaredProps: Map<String, ImmutableProp>

    /**
     * The id property declared in this type or super types.
     *
     * - If the current type is decorated by [org.babyfish.jimmer.sql.Entity], returns non-null value
     * - If the current type is decorated by [org.babyfish.jimmer.sql.MappedSuperclass],
     * find id property in current type or super types, if nothing can be found, return null
     * - Otherwise, always returns null
     */
    actual val idProp: ImmutableProp

    /**
     * The version property declared in this type or super types.
     *
     * - If the current type is decorated by [org.babyfish.jimmer.sql.Entity], returns non-null value
     * - If the current type is decorated by [org.babyfish.jimmer.sql.MappedSuperclass],
     * find version property in current type or super types, if nothing can be found, return null
     * - Otherwise, always returns null
     */
    actual val versionProp: ImmutableProp?

    /**
     * Get the logical deleted property declared in this type, exclude super types
     *
     * @return The logical deleted property, may be null.
     */
    val declaredLogicalDeletedInfo: LogicalDeletedInfo?

    /**
     * Get the logical deleted property declared in this type or super types
     *
     * @return The logical deleted property, may be null.
     */
    val logicalDeletedInfo: LogicalDeletedInfo?

    val keyMatcher: KeyMatcher

    val mappedIds: List<MappedId>

    fun isMappedIdProp(prop: ImmutableProp): Boolean

    actual val props: Map<String, ImmutableProp>

    val entityProps: Map<String, ImmutableProp>

    fun getProp(name: String): ImmutableProp

    fun getProp(id: PropId): ImmutableProp

    val embeddedPaths: Map<String, List<ImmutableProp>>

    val selectableProps: Map<String, ImmutableProp>

    val selectableScalarProps: Map<String, ImmutableProp>

    val selectableReferenceProps: Map<String, ImmutableProp>

    val referenceProps: Map<String, ImmutableProp>

    val objectCacheProps: Map<String, ImmutableProp>

    val microServiceName: String

    fun getTableName(strategy: MetadataStrategy): String

    fun getPropChain(columnName: String, strategy: MetadataStrategy): List<ImmutableProp> =
        getPropChain(columnName, strategy, false)

    fun getPropChain(columnName: String, strategy: MetadataStrategy, nullable: Boolean): List<ImmutableProp>

    interface Builder {

        fun redefine(name: String, id: Int): Builder

        fun id(id: Int, name: String, elementType: Class<*>): Builder

        fun key(id: Int, name: String, elementType: Class<*>, nullable: Boolean): Builder

        fun keyReference(
            id: Int,
            name: String,
            associationAnnotationType: Class<out Annotation>,
            elementType: Class<*>,
            nullable: Boolean
        ): Builder

        fun version(id: Int, name: String): Builder

        fun logicalDeleted(
            id: Int,
            name: String,
            elementType: Class<*>,
            nullable: Boolean
        ): Builder

        fun add(
            id: Int,
            name: String,
            category: ImmutablePropCategory,
            elementType: Class<*>,
            nullable: Boolean
        ): Builder

        fun add(
            id: Int,
            name: String,
            associationType: Class<out Annotation>,
            elementType: Class<*>,
            nullable: Boolean
        ): Builder

        fun build(): ImmutableType
    }

    companion object {

        @JvmStatic
        fun get(javaClass: Class<*>): ImmutableType = Metadata.get(javaClass)

        @JvmStatic
        fun tryGet(javaClass: Class<*>): ImmutableType? = Metadata.tryGet(javaClass)

        @JvmStatic
        fun newBuilder(
            jimmerVersion: String,
            javaClass: Class<*>,
            superTypes: Collection<@JvmSuppressWildcards ImmutableType>,
            draftFactory: BiFunction<DraftContext, Any?, Draft>?
        ): Builder {
            GeneratorVersionChecker.checkGeneratorVersion(jimmerVersion, javaClass.name, "annotation processor")
            return Metadata.newTypeBuilder(javaClass, superTypes, draftFactory)
        }

        @JvmStatic
        fun newBuilder(
            jimmerVersion: String,
            kotlinClass: KClass<*>,
            superTypes: Collection<@JvmSuppressWildcards ImmutableType>,
            draftFactory: BiFunction<DraftContext, Any?, Draft>?
        ): Builder {
            GeneratorVersionChecker.checkGeneratorVersion(jimmerVersion, kotlinClass.qualifiedName, "KSP")
            return Metadata.newTypeBuilder(kotlinClass, superTypes, draftFactory)
        }
    }
}
