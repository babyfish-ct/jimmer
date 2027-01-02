package org.babyfish.jimmer.meta

import kotlin.reflect.KClass
import org.babyfish.jimmer.json.converter.Converter
import org.babyfish.jimmer.sql.DissociateAction
import org.babyfish.jimmer.sql.meta.MetadataStrategy
import org.babyfish.jimmer.sql.meta.Storage

actual interface ImmutableProp {
    actual val id: PropId
    actual val name: String
    actual val mappedBy: ImmutableProp?
    actual val isMiddleTableDefinition: Boolean
    actual val declaringType: ImmutableType
    actual val category: ImmutablePropCategory
    actual val targetType: ImmutableType
    val elementClass: KClass<*>
        get() = Any::class
    val isNullable: Boolean
        get() = false
    val isList: Boolean
        get() = category == ImmutablePropCategory.SCALAR_LIST || category == ImmutablePropCategory.REFERENCE_LIST
    val isAssociation: Boolean
        get() = category == ImmutablePropCategory.REFERENCE || category == ImmutablePropCategory.REFERENCE_LIST
    val isId: Boolean
        get() = false

    val converter: Converter<*, *>?
        get() = null

    @Suppress("UNCHECKED_CAST")
    fun <S, T> getAssociatedIdConverter(forList: Boolean): Converter<S, T>? =
        converter as Converter<S, T>?

    val columnName: String?
        get() = null

    val embeddedColumnOverrides: Map<String, String>
        get() = emptyMap()

    val enumValues: List<Enum<*>>?
        get() = null

    val enumSqlNames: List<String>?
        get() = null

    val isLogicalDeleted: Boolean
        get() = false

    val isDiscriminator: Boolean
        get() = false

    val isFormula: Boolean
        get() = false

    val formulaSql: String?
        get() = null

    val formulaDependencies: List<List<ImmutableProp>>
        get() = emptyList()

    val isTransient: Boolean
        get() = false

    val isSerialized: Boolean
        get() = false

    val transientResolverFactory: ((Any) -> Any)?
        get() = null

    fun hasTransientResolver(): Boolean = false

    val middleTableName: String?
        get() = null

    val joinColumnName: String?
        get() = null

    val inverseJoinColumnName: String?
        get() = null

    val dissociateAction: DissociateAction
        get() = DissociateAction.LAX

    fun <S : Storage> getStorage(strategy: MetadataStrategy): S? = null

    fun isEmbedded(level: EmbeddedLevel): Boolean =
        !isFormula &&
            !isTransient &&
            category == ImmutablePropCategory.SCALAR &&
            targetType !== declaringType &&
            level.hasScalar()

    fun isScalar(level: TargetLevel): Boolean = category == ImmutablePropCategory.SCALAR || category == ImmutablePropCategory.SCALAR_LIST

    fun isAssociation(level: TargetLevel): Boolean = isAssociation

    fun isReference(level: TargetLevel): Boolean =
        category == ImmutablePropCategory.REFERENCE || category == ImmutablePropCategory.REFERENCE_LIST

    fun isReferenceList(level: TargetLevel): Boolean = category == ImmutablePropCategory.REFERENCE_LIST
}
