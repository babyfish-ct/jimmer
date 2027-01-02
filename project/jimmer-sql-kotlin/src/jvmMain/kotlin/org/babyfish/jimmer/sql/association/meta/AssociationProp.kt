package org.babyfish.jimmer.sql.association.meta

import org.babyfish.jimmer.json.converter.Converter
import org.babyfish.jimmer.json.converter.ConverterMetadata
import org.babyfish.jimmer.lang.Ref
import org.babyfish.jimmer.meta.*
import org.babyfish.jimmer.meta.spi.ImmutablePropImplementor
import org.babyfish.jimmer.sql.DissociateAction
import org.babyfish.jimmer.sql.ManyToOne
import org.babyfish.jimmer.sql.TargetTransferMode
import org.babyfish.jimmer.sql.association.Association
import org.babyfish.jimmer.sql.meta.ColumnDefinition
import org.babyfish.jimmer.sql.meta.MetadataStrategy
import org.babyfish.jimmer.sql.meta.SqlTemplate
import org.babyfish.jimmer.sql.meta.Storage
import java.lang.reflect.Method
import java.lang.reflect.Type

@Suppress("UNCHECKED_CAST")
private fun <T> unsafeNull(): T = null as T

abstract class AssociationProp(
    override val declaringType: AssociationType
) : ImmutableProp, ImmutablePropImplementor {

    override val cacheOwnerType: ImmutableType
        get() = declaringType.cacheOwnerType

    override val propCacheSlot: Int
        get() = declaringType.propCacheSlot + id.asIndex()

    override val associationOrdinal: Int
        get() = (declaringType.baseProp as ImmutablePropImplementor).associationOrdinal

    override val category: ImmutablePropCategory
        get() = ImmutablePropCategory.REFERENCE

    override val returnClass: Class<*>
        get() = elementClass

    override val genericType: Type
        get() = elementClass

    override val dissociateAction: DissociateAction
        get() = DissociateAction.NONE

    override fun isEmbedded(level: EmbeddedLevel): Boolean =
        level.hasReference() && targetType!!.idProp!!.isEmbedded(EmbeddedLevel.SCALAR)

    override fun isAssociation(level: TargetLevel): Boolean = true

    override fun isReference(level: TargetLevel): Boolean = true

    override fun isScalar(level: TargetLevel): Boolean = false

    override val isScalarList: Boolean
        get() = false

    override fun isReferenceList(level: TargetLevel): Boolean = false

    override val isNullable: Boolean
        get() = false

    override val isInputNotNull: Boolean
        get() = true

    override val isMutable: Boolean
        get() = true

    override val associationAnnotation: Annotation?
        get() = null

    override val primaryAnnotationType: Class<out Annotation>
        get() = ManyToOne::class.java

    override val targetTransferMode: TargetTransferMode
        get() = TargetTransferMode.AUTO

    override val isTransient: Boolean
        get() = false

    override fun hasTransientResolver(): Boolean = false

    override val isFormula: Boolean
        get() = false

    override val isDiscriminator: Boolean
        get() = false

    override fun isTargetForeignKeyReal(strategy: MetadataStrategy): Boolean = true

    @Suppress("UNCHECKED_CAST")
    override fun <S : Storage> getStorage(strategy: MetadataStrategy): S = unsafeNull()

    override val sqlTemplate: SqlTemplate?
        get() = null

    override val isView: Boolean
        get() = false

    override val idViewProp: ImmutableProp?
        get() = null

    override val idViewBaseProp: ImmutableProp?
        get() = null

    override val manyToManyViewBaseProp: ImmutableProp?
        get() = null

    override val manyToManyViewBaseDeeperProp: ImmutableProp?
        get() = null

    override val converterMetadata: ConverterMetadata?
        get() = null

    override fun <S, T> getConverter(): Converter<S, T> = unsafeNull()

    override fun <S, T> getConverter(forList: Boolean): Converter<S, T> = unsafeNull()

    override fun <S, T> getAssociatedIdConverter(forList: Boolean): Converter<S, T> = unsafeNull()

    override val isId: Boolean
        get() = false

    override val isVersion: Boolean
        get() = false

    override val isLogicalDeleted: Boolean
        get() = false

    override val mappedBy: ImmutableProp?
        get() = null

    override val opposite: ImmutableProp?
        get() = null

    override val real: ImmutableProp
        get() = this

    override val dependencies: List<Dependency>
        get() = emptyList()

    override val propsDependOnSelf: List<ImmutableProp>
        get() = emptyList()

    override val defaultValueRef: Ref<Any>?
        get() = null

    override fun hasDatabaseDefaultValue(): Boolean = false

    override val isExcludedFromAllScalars: Boolean
        get() = false

    override val orderedItems: List<OrderedItem>
        get() = emptyList()

    override val isRemote: Boolean
        get() = false

    override fun toOriginal(): ImmutableProp = this

    override fun hasStorage(): Boolean = true

    override val isColumnDefinition: Boolean
        get() = true

    override val isMiddleTableDefinition: Boolean
        get() = false

    override val isRecursive: Boolean
        get() = false

    override fun toString(): String = "$declaringType.$name"

    class Source(declaringType: AssociationType) : AssociationProp(declaringType) {

        override val id: PropId
            get() = PropId.byIndex(0)

        override val name: String
            get() = "source"

        override val elementClass: Class<*>
            get() = declaringType.sourceType.javaClass

        override val targetType: ImmutableType
            get() = declaringType.sourceType

        @Suppress("UNCHECKED_CAST")
        override fun <A : Annotation> getAnnotation(annotationType: Class<A>): A? =
            GETTER.getAnnotation(annotationType) as A?

        @Suppress("UNCHECKED_CAST")
        override fun <A : Annotation> getAnnotations(annotationType: Class<A>): Array<A> =
            GETTER.getAnnotationsByType(annotationType) as Array<A>

        @Suppress("UNCHECKED_CAST")
        override val annotations: Array<Annotation>
            get() = GETTER.annotations as Array<Annotation>

        override val javaGetter: Method?
            get() = GETTER

        @Suppress("UNCHECKED_CAST")
        override fun <S : Storage> getStorage(strategy: MetadataStrategy): S =
            declaringType.getMiddleTable(strategy).columnDefinition as S

        companion object {

            private val GETTER: Method = try {
                Association::class.java.getMethod("source")
            } catch (ex: NoSuchMethodException) {
                throw AssertionError("Internal bug: Cannot get Association.source")
            }
        }
    }

    class Target(declaringType: AssociationType) : AssociationProp(declaringType) {

        override val id: PropId
            get() = PropId.byIndex(1)

        override val name: String
            get() = "target"

        override val elementClass: Class<*>
            get() = declaringType.targetType.javaClass

        override val targetType: ImmutableType
            get() = declaringType.targetType

        @Suppress("UNCHECKED_CAST")
        override fun <A : Annotation> getAnnotation(annotationType: Class<A>): A? =
            GETTER.getAnnotation(annotationType) as A?

        @Suppress("UNCHECKED_CAST")
        override fun <A : Annotation> getAnnotations(annotationType: Class<A>): Array<A> =
            GETTER.getAnnotationsByType(annotationType) as Array<A>

        @Suppress("UNCHECKED_CAST")
        override val annotations: Array<Annotation>
            get() = GETTER.annotations as Array<Annotation>

        override val javaGetter: Method?
            get() = GETTER

        @Suppress("UNCHECKED_CAST")
        override fun <S : Storage> getStorage(strategy: MetadataStrategy): S =
            declaringType.getMiddleTable(strategy).targetColumnDefinition as S

        companion object {

            private val GETTER: Method = try {
                Association::class.java.getMethod("target")
            } catch (ex: NoSuchMethodException) {
                throw AssertionError("Internal bug: Cannot get Association.source")
            }
        }
    }
}
