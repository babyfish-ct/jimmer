package org.babyfish.jimmer.sql.kt.impl

import org.babyfish.jimmer.ImmutableObjects
import org.babyfish.jimmer.meta.ImmutableProp
import org.babyfish.jimmer.meta.ImmutablePropCategory
import org.babyfish.jimmer.meta.ImmutableType
import org.babyfish.jimmer.meta.PropId
import org.babyfish.jimmer.runtime.DraftContext
import org.babyfish.jimmer.runtime.DraftSpi
import org.babyfish.jimmer.sql.association.Association
import org.babyfish.jimmer.sql.ast.Selection
import org.babyfish.jimmer.sql.runtime.SqlConnection
import kotlin.reflect.KClass

internal class NativeAssociationMetadata(
    val sourceType: ImmutableType,
    val targetType: ImmutableType,
    val middleTable: String,
    val sourceColumn: String,
    val targetColumn: String
) {
    companion object {
        fun of(prop: ImmutableProp): NativeAssociationMetadata {
            if (prop.category == ImmutablePropCategory.REFERENCE && prop.middleTableName == null && prop.mappedBy == null) {
                val sourceType = prop.declaringType
                return NativeAssociationMetadata(
                    sourceType,
                    prop.targetType,
                    nativeTableName(sourceType),
                    nativeColumnName(sourceType.idProp),
                    nativeAssociationColumnName(prop)
                )
            }
            val owning = prop.mappedBy ?: prop
            val middle = owning.middleTableName
                ?: throw IllegalArgumentException("Property \"$prop\" is not backed by a middle table")
            val owningSource = owning.declaringType
            val owningTarget = owning.targetType
            val joinColumn = owning.joinColumnName ?: "${nativeTableName(owningSource)}_ID"
            val inverseJoinColumn = owning.inverseJoinColumnName ?: "${nativeTableName(owningTarget)}_ID"
            return if (prop === owning) {
                NativeAssociationMetadata(owningSource, owningTarget, middle, joinColumn, inverseJoinColumn)
            } else {
                NativeAssociationMetadata(prop.declaringType, prop.targetType, middle, inverseJoinColumn, joinColumn)
            }
        }
    }
}

internal class NativeAssociationProp(
    override val declaringType: ImmutableType,
    override val id: PropId,
    override val name: String,
    override val targetType: ImmutableType,
    override val columnName: String
) : ImmutableProp {
    override val mappedBy: ImmutableProp? get() = null
    override val isMiddleTableDefinition: Boolean get() = false
    override val category: ImmutablePropCategory get() = ImmutablePropCategory.REFERENCE
    override val elementClass: KClass<*> get() = targetType.kotlinClass
    override val isNullable: Boolean get() = false
    override val isId: Boolean get() = false
    override val isList: Boolean get() = false
    override val isAssociation: Boolean get() = true
    override fun toString(): String = name
}

internal class NativeAssociationType(
    val metadata: NativeAssociationMetadata
) : ImmutableType {
    private val sourceProp = NativeAssociationProp(
        this, PropId.byIndex(0), "source", metadata.sourceType, metadata.sourceColumn
    )
    private val targetProp = NativeAssociationProp(
        this, PropId.byIndex(1), "target", metadata.targetType, metadata.targetColumn
    )
    private val propMap: Map<String, ImmutableProp> = linkedMapOf(
        "source" to sourceProp,
        "target" to targetProp
    )

    override val microServiceName: String? get() = null
    override val version: String get() = "native-association"
    override val kotlinClass: KClass<*> get() = Association::class
    override val superTypes: Set<ImmutableType> get() = emptySet()
    override val draftFactory: ((DraftContext?, Any?) -> DraftSpi)? get() = null
    override val props: Map<String, ImmutableProp> get() = propMap
    override val idProp: ImmutableProp get() = sourceProp
    override val versionProp: ImmutableProp? get() = null
    override val declaredProps: Map<String, ImmutableProp> get() = propMap
    override val allTypes: Set<ImmutableType> get() = setOf(this)
    override val directDerivedTypes: Set<ImmutableType> get() = emptySet()
    override val allDerivedTypes: Set<ImmutableType> get() = emptySet()
    override val isEntity: Boolean get() = false
    override val isInstantiable: Boolean get() = false
    override val isMappedSuperclass: Boolean get() = false
    override val isEmbeddable: Boolean get() = false
    override val immutableAnnotation: Annotation? get() = null
    override val tableName: String? get() = metadata.middleTable
    override fun toString(): String =
        "Association<${metadata.sourceType.kotlinClass.simpleName}, ${metadata.targetType.kotlinClass.simpleName}>"
}

internal class NativeAssociationSelectionPlan(
    private val core: NativeTableCore,
    private val nullable: Boolean
) : NativeSelectionPlan<Any?> {
    override fun prepare(
        scope: NativeQueryScope,
        columns: MutableList<NativeSelectColumn>
    ): NativePreparedSelection<Any?> {
        val meta = (core.immutableType as NativeAssociationType).metadata
        val start = columns.size
        val sourceIndex = columns.size
        columns.add(
            NativeSelectColumn(
                NativeColumnNode<Any>(core, meta.sourceType.idProp, meta.sourceColumn),
                meta.sourceType.idProp
            )
        )
        val targetIndex = columns.size
        columns.add(
            NativeSelectColumn(
                NativeColumnNode<Any>(core, meta.targetType.idProp, meta.targetColumn),
                meta.targetType.idProp
            )
        )
        val count = columns.size - start
        return NativePreparedSelection(count) { values ->
            val sourceId = values[sourceIndex]
            val targetId = values[targetIndex]
            if (nullable && sourceId == null && targetId == null) null
            else Association(
                ImmutableObjects.makeIdOnly<Any>(meta.sourceType, sourceId),
                ImmutableObjects.makeIdOnly<Any>(meta.targetType, targetId)
            )
        }
    }
}
