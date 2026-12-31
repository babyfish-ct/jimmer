package org.babyfish.jimmer.meta

import org.babyfish.jimmer.json.JsonCodec
import org.babyfish.jimmer.json.converter.Converter
import org.babyfish.jimmer.json.converter.ConverterMetadata
import org.babyfish.jimmer.lang.Ref
import org.babyfish.jimmer.runtime.ImmutableSpi
import org.babyfish.jimmer.sql.DissociateAction
import org.babyfish.jimmer.sql.TargetTransferMode
import org.babyfish.jimmer.sql.meta.MetadataStrategy
import org.babyfish.jimmer.sql.meta.SqlTemplate
import org.babyfish.jimmer.sql.meta.Storage
import java.lang.reflect.Type

actual interface ImmutableProp {

    actual val declaringType: ImmutableType

    actual val id: PropId

    actual val name: String

    actual val category: ImmutablePropCategory

    val elementClass: Class<*>

    val returnClass: Class<*>

    val genericType: Type

    fun isEmbedded(level: EmbeddedLevel): Boolean

    fun isScalar(level: TargetLevel): Boolean

    val isScalarList: Boolean

    fun isAssociation(level: TargetLevel): Boolean

    fun isReference(level: TargetLevel): Boolean

    fun isReferenceList(level: TargetLevel): Boolean

    val isNullable: Boolean

    val isInputNotNull: Boolean

    val isMutable: Boolean

    fun <A : Annotation> getAnnotation(annotationType: Class<A>): A?

    val annotations: Array<Annotation>

    fun <A : Annotation> getAnnotations(annotationType: Class<A>): Array<A>

    val associationAnnotation: Annotation?

    val primaryAnnotationType: Class<out Annotation>

    val isTransient: Boolean

    fun hasTransientResolver(): Boolean

    val isFormula: Boolean

    val isDiscriminator: Boolean

    fun isTargetForeignKeyReal(strategy: MetadataStrategy): Boolean

    val targetTransferMode: TargetTransferMode

    val sqlTemplate: SqlTemplate?

    val isView: Boolean

    val idViewProp: ImmutableProp?

    val idViewBaseProp: ImmutableProp?

    val manyToManyViewBaseProp: ImmutableProp?

    val manyToManyViewBaseDeeperProp: ImmutableProp?

    val converterMetadata: ConverterMetadata?

    fun <S, T> getConverter(): Converter<S, T>

    fun <S, T> getConverter(forList: Boolean): Converter<S, T>

    fun <S, T> getAssociatedIdConverter(forList: Boolean): Converter<S, T>

    val dissociateAction: DissociateAction

    fun hasStorage(): Boolean

    val isColumnDefinition: Boolean

    actual val isMiddleTableDefinition: Boolean

    val isRecursive: Boolean

    fun <S : Storage> getStorage(strategy: MetadataStrategy): S

    val isId: Boolean

    val isVersion: Boolean

    val isLogicalDeleted: Boolean

    val isMappedId: Boolean
        get() = declaringType.isMappedIdProp(this)

    actual val targetType: ImmutableType

    val orderedItems: List<OrderedItem>

    val comparator: Comparator<*>?
        get() {
            val orderItems = orderedItems
            if (orderItems.isEmpty()) {
                return null
            }
            return orderItems
                .map { orderedItem ->
                    var comparator: Comparator<Comparable<Any?>?> =
                        if (orderedItem.isDesc) {
                            Comparator<Comparable<Any?>?> { a, b -> b!!.compareTo(a) }
                        } else {
                            Comparator<Comparable<Any?>?> { a, b -> a!!.compareTo(b) }
                        }
                    comparator = when (orderedItem.nullsOrder) {
                        NullOrderMode.NULLS_FIRST -> Comparator.nullsFirst<Comparable<Any?>?>(comparator)
                        NullOrderMode.NULLS_LAST -> Comparator.nullsLast<Comparable<Any?>?>(comparator)
                        NullOrderMode.UNSPECIFIED -> comparator
                    }
                    val orderPropId = orderedItem.prop.id
                    Comparator<ImmutableSpi> { a, b ->
                        comparator.compare(
                            a.__get(orderPropId) as Comparable<Any?>?,
                            b.__get(orderPropId) as Comparable<Any?>?
                        )
                    }
                }
                .reduceOrNull { left, right -> left.thenComparing(right) }
        }

    actual val mappedBy: ImmutableProp?

    val opposite: ImmutableProp?

    /**
     * @return `mappedBy ?: this`
     */
    val real: ImmutableProp

    val dependencies: List<Dependency>

    val propsDependOnSelf: List<ImmutableProp>

    val defaultValueRef: Ref<Any>?

    fun getDefaultValueRef(jsonCodec: JsonCodec?): Ref<Any>? = defaultValueRef

    fun hasDefaultValue(): Boolean = defaultValueRef != null

    fun hasDatabaseDefaultValue(): Boolean

    val isExcludedFromAllScalars: Boolean

    val isRemote: Boolean

    fun toOriginal(): ImmutableProp
}
