package org.babyfish.jimmer.sql.association.meta

import org.babyfish.jimmer.Draft
import org.babyfish.jimmer.impl.util.PropCache
import org.babyfish.jimmer.meta.*
import org.babyfish.jimmer.meta.impl.AbstractImmutableTypeImpl
import org.babyfish.jimmer.meta.spi.ImmutablePropImplementor
import org.babyfish.jimmer.meta.spi.ImmutableTypeImplementor
import org.babyfish.jimmer.runtime.DraftContext
import org.babyfish.jimmer.sql.association.Association
import org.babyfish.jimmer.sql.meta.JoinTableFilterInfo
import org.babyfish.jimmer.sql.meta.MetadataStrategy
import org.babyfish.jimmer.sql.meta.MiddleTable
import java.util.*
import java.util.function.BiFunction

class AssociationType private constructor(
    val baseProp: ImmutableProp
) : AbstractImmutableTypeImpl(), ImmutableTypeImplementor {

    private val basePropImplementor: ImmutablePropImplementor =
        baseProp as ImmutablePropImplementor

    override val cacheOwnerType: ImmutableType = basePropImplementor.cacheOwnerType

    private val associationOrdinal: Int = basePropImplementor.associationOrdinal

    override val typeCacheSlot: Int = associationOrdinal + 1

    val propCacheSlot: Int = cacheOwnerType.props.size + associationOrdinal * 2

    init {
        val mappedBy = baseProp.mappedBy
        if (!(mappedBy ?: baseProp).isMiddleTableDefinition) {
            throw IllegalArgumentException(
                "\"" +
                    baseProp +
                    "\" is neither association bases on middle table nor " +
                    "inverse association of that"
            )
        }
    }

    val sourceType: ImmutableType = baseProp.declaringType

    val targetType: ImmutableType = baseProp.targetType!!

    val sourceProp: AssociationProp = AssociationProp.Source(this)

    val targetProp: AssociationProp = AssociationProp.Target(this)

    private val _props: Map<String, ImmutableProp> = run {
        val map = LinkedHashMap<String, ImmutableProp>()
        map[sourceProp.name] = sourceProp
        map[targetProp.name] = targetProp
        Collections.unmodifiableMap(map)
    }

    val joinTableDeletedInfo: LogicalDeletedInfo? =
        LogicalDeletedInfo.of(baseProp.mappedBy ?: baseProp)

    val joinTableFilterInfo: JoinTableFilterInfo? =
        JoinTableFilterInfo.of(baseProp.mappedBy ?: baseProp)

    override val typeCacheSlotCount: Int
        get() = (cacheOwnerType as ImmutableTypeImplementor).typeCacheSlotCount

    override val propCacheSlotCount: Int
        get() = (cacheOwnerType as ImmutableTypeImplementor).propCacheSlotCount

    override val fakeUpdateProp: ImmutableProp?
        get() = null

    fun getMiddleTable(strategy: MetadataStrategy): MiddleTable {
        val mappedBy = baseProp.mappedBy
        if (mappedBy != null) {
            return mappedBy.getStorage<MiddleTable>(strategy)!!.inverse
        }
        return baseProp.getStorage<MiddleTable>(strategy)!!
    }

    override val javaClass: Class<*>
        get() = Association::class.java

    override val isKotlinClass: Boolean
        get() = false

    override val isEntity: Boolean
        get() = true

    override val isMappedSuperclass: Boolean
        get() = false

    override val isEmbeddable: Boolean
        get() = false

    override val immutableAnnotation: Annotation?
        get() = null

    override val declaredProps: Map<String, ImmutableProp>
        get() = _props

    override val props: Map<String, ImmutableProp>
        get() = _props

    override val embeddedPaths: Map<String, List<ImmutableProp>>
        get() = Collections.emptyMap()

    override val entityProps: Map<String, ImmutableProp>
        get() = _props

    override val selectableProps: Map<String, ImmutableProp>
        get() = _props

    override val selectableScalarProps: Map<String, ImmutableProp>
        get() = Collections.emptyMap()

    override val selectableReferenceProps: Map<String, ImmutableProp>
        get() = _props

    override val referenceProps: Map<String, ImmutableProp>
        get() = _props

    override val objectCacheProps: Map<String, ImmutableProp>
        get() = _props

    override fun getProp(name: String): ImmutableProp =
        _props[name] ?: throw IllegalArgumentException(
            "There is no property \"" + name + "\" in \"" + this + "\""
        )

    override fun getProp(id: PropId): ImmutableProp {
        val index = id.asIndex()
        if (index == -1) {
            return getProp(id.asName()!!)
        }
        return when (index) {
            0 -> sourceProp
            1 -> targetProp
            else -> throw IllegalArgumentException(
                "There is no property whose id is " + id + " in \"" + this + "\""
            )
        }
    }

    override val draftFactory: BiFunction<DraftContext, Any?, Draft>
        get() = throw UnsupportedOperationException("draftFactory is not supported by AssociationType")

    override fun isAssignableFrom(type: ImmutableType): Boolean = false

    override val primarySuperType: ImmutableType?
        get() = null

    override val superTypes: Set<ImmutableType>
        get() = Collections.emptySet()

    override val allTypes: Set<ImmutableType>
        get() = Collections.emptySet()

    override val idProp: ImmutableProp
        get() = throw UnsupportedOperationException("Id property is not supported by association type")

    override val versionProp: ImmutableProp?
        get() = null

    override val declaredLogicalDeletedInfo: LogicalDeletedInfo?
        get() = null

    override val logicalDeletedInfo: LogicalDeletedInfo?
        get() = null

    override val keyMatcher: KeyMatcher
        get() = KeyMatcher.EMPTY

    override val mappedIds: List<MappedId>
        get() = Collections.emptyList()

    override fun isMappedIdProp(prop: ImmutableProp): Boolean = false

    override val microServiceName: String
        get() = baseProp.declaringType.microServiceName

    override fun getTableName(strategy: MetadataStrategy): String =
        getMiddleTable(strategy).tableName

    override fun toString(): String = "MiddleTable($baseProp)"

    companion object {

        private val CACHE: PropCache<AssociationType> =
            PropCache({ AssociationType(it) }, false)

        @JvmStatic
        fun of(prop: ImmutableProp): AssociationType = CACHE.get(prop)

        @JvmStatic
        fun of(prop: TypedProp.Association<*, *>): AssociationType = CACHE.get(prop.unwrap())
    }
}
