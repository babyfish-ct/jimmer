package org.babyfish.jimmer.meta.impl

import kotlin.reflect.KClass
import kotlin.reflect.KProperty1
import kotlin.reflect.full.declaredMemberProperties
import org.babyfish.jimmer.Formula
import org.babyfish.jimmer.Scalar
import org.babyfish.jimmer.impl.util.Classes
import org.babyfish.jimmer.json.converter.Converter
import org.babyfish.jimmer.json.converter.ConverterMetadata
import org.babyfish.jimmer.json.converter.JsonConverter
import org.babyfish.jimmer.json.JsonCodec
import org.babyfish.jimmer.json.JsonFormat
import org.babyfish.jimmer.lang.Generics
import org.babyfish.jimmer.lang.Ref
import org.babyfish.jimmer.meta.*
import org.babyfish.jimmer.meta.spi.ImmutablePropImplementor
import org.babyfish.jimmer.sql.*
import org.babyfish.jimmer.sql.meta.*
import org.babyfish.jimmer.sql.meta.impl.MetaCache
import org.babyfish.jimmer.sql.meta.impl.MetadataLiterals
import org.babyfish.jimmer.sql.meta.impl.Storages
import java.lang.reflect.*
import java.util.*
import java.util.concurrent.locks.Lock
import java.util.concurrent.locks.ReentrantLock
import java.util.regex.Pattern

@JvmSuppressWildcards
class ImmutablePropImpl : ImmutableProp, ImmutablePropImplementor {

    private val declaringType0: ImmutableTypeImpl

    private val id0: PropId

    private val name0: String

    private val category0: ImmutablePropCategory

    private val elementClass0: Class<*>

    private val returnClass0: Class<*>

    private val genericType0: Type

    private val nullable0: Boolean

    private val inputNotNull0: Boolean

    private val kotlinProp0: KProperty1<*, *>?

    private val javaGetter0: Method

    private val associationAnnotation0: Annotation?

    private val primaryAnnotationType0: Class<out Annotation>

    private val targetTransferMode0: TargetTransferMode

    private val transient0: Boolean

    private val hasTransientResolver0: Boolean

    private val formula0: Boolean

    private val sqlTemplate0: SqlTemplate?

    private val dissociateAction0: DissociateAction

    private val original0: ImmutablePropImpl?

    private var propCacheSlot0 = -1

    private var associationOrdinal0 = -1

    private var converterMetadata0: ConverterMetadata? = null

    private var converterMetadataResolved = false

    private var storageType = 0

    private var targetType0: ImmutableTypeImpl? = null

    private var targetTypeResolved = false

    private var orderedItems0: List<OrderedItem>? = null

    private var mappedBy0: ImmutableProp? = null

    private var acceptedMappedBy0: ImmutableProp? = null

    private var mappedByResolved = false

    private var opposite0: ImmutableProp? = null

    private var oppositeResolved = false

    private var dependencies0: List<Dependency>? = null

    private var propsDependOnSelf0: List<ImmutableProp>? = null

    private var defaultLiteralRef0: Ref<Any>? = null

    private var isExcludedFromAllScalarsRef0: Boolean? = null

    private var idViewProp0: ImmutableProp? = null

    private var idViewPropResolved = false

    private var idViewBaseProp0: ImmutableProp? = null

    private var idViewBasePropResolved = false

    private var manyToManyViewBaseProp0: ImmutableProp? = null

    private var manyToManyViewBaseDeeperProp0: ImmutableProp? = null

    private var manyToManyViewBasePropResolved = false

    private var isRemote0: Boolean? = null

    private val storageCache: MetaCache<Storage> =
        MetaCache {
            Storages.of(this, it)
                ?: throw AssertionError("Internal bug: creator of MetaCache cannot return null")
        }

    private val isTargetForeignKeyRealCache: MetaCache<Boolean> =
        MetaCache { isTargetForeignKeyReal0(it) }

    constructor(
        declaringType: ImmutableTypeImpl,
        id: PropId,
        name: String,
        category: ImmutablePropCategory,
        elementClass: Class<*>,
        nullable: Boolean,
        associationType: Class<out Annotation>?
    ) {
        this.declaringType0 = declaringType
        this.id0 = id
        this.name0 = name
        this.category0 = category
        this.elementClass0 = elementClass
        this.nullable0 = nullable
        this.original0 = null

        val kotlinClass = declaringType.getKotlinClass()
        val kotlinProp = if (kotlinClass != null) {
            kotlinClass.declaredMemberProperties.first { name == it.name }
        } else {
            null
        }
        this.kotlinProp0 = kotlinProp
        var getter: Method? = null
        try {
            getter = declaringType.javaClass.getDeclaredMethod(name)
        } catch (ignored: NoSuchMethodException) {
        }
        try {
            getter = declaringType.javaClass.getDeclaredMethod(
                "get" + name.substring(0, 1).uppercase() + name.substring(1)
            )
        } catch (ignored: NoSuchMethodException) {
        }
        try {
            getter = declaringType.javaClass.getDeclaredMethod(
                "is" + name.substring(0, 1).uppercase() + name.substring(1)
            )
            if (getter.returnType != Boolean::class.javaPrimitiveType) {
                getter = null
            }
        } catch (ignored: NoSuchMethodException) {
        }
        if (getter == null) {
            throw AssertionError(
                "Internal bug: Cannot find the getter of prop \"" +
                    name +
                    "\" of the interface \"" +
                    declaringType.javaClass.name +
                    "\""
            )
        }
        this.javaGetter0 = getter
        this.returnClass0 = getter.returnType
        this.genericType0 = getter.genericReturnType

        val oneToMany = getAnnotation(OneToMany::class.java)
        val oneToOne = getAnnotation(OneToOne::class.java)
        val targetTransferMode: TargetTransferMode
        if (oneToMany != null) {
            targetTransferMode = oneToMany.targetTransferMode
        } else if (oneToOne != null) {
            targetTransferMode = oneToOne.targetTransferMode
            if (targetTransferMode != TargetTransferMode.AUTO && oneToOne.mappedBy.isEmpty()) {
                throw ModelException(
                    "Illegal property \"" +
                        this +
                        "\", `targetTransferMode` can only be specified when `mappedBy` is specified too"
                )
            }
        } else {
            targetTransferMode = TargetTransferMode.AUTO
        }
        this.targetTransferMode0 = targetTransferMode

        val trans = getAnnotation(Transient::class.java)
        this.transient0 = trans != null
        this.hasTransientResolver0 = trans != null && (
            trans.value != Void.TYPE || trans.ref.isNotEmpty()
            )

        val formula = getAnnotation(Formula::class.java)
        if (declaringType.isEmbeddable && formula != null && formula.sql.isNotEmpty()) {
            throw ModelException(
                "Illegal property \"" +
                    this +
                    "\", The sql based formula property cannot be declared in embeddable type"
            )
        }
        this.formula0 = formula != null
        if (formula != null && isAssociation(TargetLevel.ENTITY)) {
            throw ModelException(
                "Illegal property \"" +
                    this +
                    "\", it is decorated by \"" +
                    Formula::class.java.name +
                    "\" so that it cannot be association"
            )
        }
        val discriminator = getAnnotation(Discriminator::class.java)
        if (discriminator != null) {
            if (category != ImmutablePropCategory.SCALAR || (elementClass != String::class.java && !elementClass.isEnum)) {
                throw ModelException(
                    "Illegal property \"" +
                        this +
                        "\", it is decorated by \"" +
                        Discriminator::class.java.name +
                        "\" so that it must be scalar string or enum property"
                )
            }
        }

        val joinSql = getAnnotation(JoinSql::class.java)
        val sqlTemplate: SqlTemplate? = if (formula != null && formula.sql.isNotEmpty()) {
            try {
                FormulaTemplate.of(formula.sql)
            } catch (ex: IllegalArgumentException) {
                throw ModelException(
                    "Illegal property \"" +
                        this +
                        "\", the formula sql template: " +
                        ex.message
                )
            }
        } else if (joinSql != null) {
            JoinTemplate.of(joinSql.value)
        } else {
            null
        }
        this.sqlTemplate0 = sqlTemplate

        val manyToOne = getAnnotation(ManyToOne::class.java)
        val inputNotNull = if (manyToOne != null) {
            manyToOne.inputNotNull
        } else {
            oneToOne != null && oneToOne.inputNotNull
        }
        this.inputNotNull0 = inputNotNull
        if (isInputNotNull && !nullable) {
            throw ModelException(
                "Illegal property \"" +
                    this +
                    "\", the `inputNotNull` cannot be specified for non-null property"
            )
        }
        val onDissociate = getAnnotation(OnDissociate::class.java)
        if (onDissociate != null) {
            if (category != ImmutablePropCategory.REFERENCE) {
                throw ModelException(
                    "Illegal property \"" +
                        this +
                        "\", only reference property can be decorated by @OnDissociate"
                )
            }
            if (oneToOne != null && oneToOne.mappedBy.isNotEmpty()) {
                throw ModelException(
                    "Illegal property \"" +
                        this +
                        "\", the one-to-one property with `mappedBy` cannot be decorated by @OnDissociate"
                )
            }
            this.dissociateAction0 = onDissociate.value
        } else {
            this.dissociateAction0 = DissociateAction.NONE
        }

        if (associationType != null) {
            this.associationAnnotation0 = getAnnotation(associationType)
            this.primaryAnnotationType0 = associationType
        } else {
            this.associationAnnotation0 = null
            this.primaryAnnotationType0 = when {
                isId -> Id::class.java
                isVersion -> Version::class.java
                isLogicalDeleted -> LogicalDeleted::class.java
                discriminator != null -> Discriminator::class.java
                isFormula -> Formula::class.java
                isTransient -> Transient::class.java
                getAnnotation(IdView::class.java) != null -> IdView::class.java
                getAnnotation(ManyToManyView::class.java) != null -> ManyToManyView::class.java
                else -> Scalar::class.java
            }
        }
    }

    constructor(
        original: ImmutablePropImpl,
        declaringType: ImmutableTypeImpl,
        id: PropId?
    ) {
        if (!original.declaringType.isAssignableFrom(declaringType)) {
            throw IllegalArgumentException(
                "The new declaring type \"" +
                    declaringType +
                    "\" is illegal, it is not derived type of original declaring type \"" +
                    original.declaringType +
                    "\""
            )
        }
        var orig = original
        while (orig.original0 != null) {
            orig = orig.original0!!
        }
        this.declaringType0 = declaringType
        this.id0 = id ?: orig.id0
        this.name0 = orig.name0
        this.category0 = orig.category0
        val genericType = Generics.resolve(
            orig.javaGetter0.genericReturnType,
            declaringType.javaClass,
            orig.declaringType0.javaClass
        )
        this.genericType0 = genericType
        val returnClass = rawClass(genericType)
        this.returnClass0 = returnClass
        this.elementClass0 = if (orig.category0.isList) {
            elementClass(genericType, orig.elementClass0)
        } else {
            returnClass
        }
        this.nullable0 = orig.nullable0
        this.inputNotNull0 = orig.inputNotNull0
        this.kotlinProp0 = orig.kotlinProp0
        this.javaGetter0 = orig.javaGetter0
        this.associationAnnotation0 = orig.associationAnnotation0
        this.primaryAnnotationType0 = orig.primaryAnnotationType0
        this.targetTransferMode0 = orig.targetTransferMode0
        this.transient0 = orig.transient0
        this.formula0 = orig.formula0
        this.sqlTemplate0 = orig.sqlTemplate0
        this.hasTransientResolver0 = orig.hasTransientResolver0
        this.dissociateAction0 = orig.dissociateAction0
        this.original0 = orig
    }

    override val declaringType: ImmutableType
        get() = declaringType0

    override val cacheOwnerType: ImmutableType
        get() = declaringType0

    override val propCacheSlot: Int
        get() = propCacheSlot0

    override val associationOrdinal: Int
        get() = associationOrdinal0

    fun setPropCacheSlot(propCacheSlot: Int) {
        propCacheSlot0 = propCacheSlot
    }

    fun setAssociationOrdinal(associationOrdinal: Int) {
        associationOrdinal0 = associationOrdinal
    }

    override val id: PropId
        get() = id0

    override val name: String
        get() = name0

    override val category: ImmutablePropCategory
        get() = category0

    override val elementClass: Class<*>
        get() = elementClass0

    override val returnClass: Class<*>
        get() = returnClass0

    override val genericType: Type
        get() = genericType0

    override fun isEmbedded(level: EmbeddedLevel): Boolean {
        val targetType = this.targetType
        if (level.hasReference() &&
            isReference(TargetLevel.PERSISTENT) &&
            targetType!!.idProp!!.isEmbedded(EmbeddedLevel.SCALAR)
        ) {
            return true
        }
        return level.hasScalar() && targetType != null && targetType.isEmbeddable
    }

    override fun isScalar(level: TargetLevel): Boolean {
        if (level == TargetLevel.OBJECT) {
            return category0 == ImmutablePropCategory.SCALAR
        }
        val targetType = this.targetType
        return targetType == null || !targetType.isEntity
    }

    override val isScalarList: Boolean
        get() = category0 == ImmutablePropCategory.SCALAR_LIST

    override fun isAssociation(level: TargetLevel): Boolean {
        if (!category0.isAssociation) {
            return false
        }
        val ordinal = level.ordinal
        if (ordinal >= TargetLevel.ENTITY.ordinal && !targetType!!.isEntity) {
            return false
        }
        if (ordinal >= TargetLevel.PERSISTENT.ordinal && (transient0 || isRemote)) {
            return false
        }
        return true
    }

    override fun isReference(level: TargetLevel): Boolean =
        category0 == ImmutablePropCategory.REFERENCE && isAssociation(level)

    override fun isReferenceList(level: TargetLevel): Boolean =
        category0 == ImmutablePropCategory.REFERENCE_LIST && isAssociation(level)

    override val isNullable: Boolean
        get() = nullable0

    override val isInputNotNull: Boolean
        get() = inputNotNull0

    override val isMutable: Boolean
        get() {
            if (primaryAnnotationType0 == Discriminator::class.java) {
                return false
            }
            return !formula0 || sqlTemplate0 is FormulaTemplate
        }

    override val javaGetter: Method?
        get() = javaGetter0

    override fun <A : Annotation> getAnnotation(annotationType: Class<A>): A? {
        val kotlinProp = kotlinProp0
        if (kotlinProp != null) {
            val annotation = kotlinProp.annotations.firstOrNull {
                it.annotationType() == annotationType
            }
            if (annotation != null) {
                @Suppress("UNCHECKED_CAST")
                return annotation as A
            }
        }
        return javaGetter0.getAnnotation(annotationType)
    }

    override val annotations: Array<Annotation>
        get() {
            val getterArr = javaGetter0.annotations
            var propArr: Array<Annotation>? = null
            val kotlinProp = kotlinProp0
            if (kotlinProp != null) {
                propArr = kotlinProp.annotations.toTypedArray()
            }
            if (propArr == null || propArr.isEmpty()) {
                return getterArr
            }
            val mergedArr = arrayOfNulls<Annotation>(propArr.size + getterArr.size)
            System.arraycopy(propArr, 0, mergedArr, 0, propArr.size)
            System.arraycopy(getterArr, 0, mergedArr, propArr.size, getterArr.size)
            @Suppress("UNCHECKED_CAST")
            return mergedArr as Array<Annotation>
        }

    override fun <A : Annotation> getAnnotations(annotationType: Class<A>): Array<A> {
        val getterArr = javaGetter0.getAnnotationsByType(annotationType)
        var propArr: Array<A>? = null
        val kotlinProp = kotlinProp0
        if (kotlinProp != null) {
            @Suppress("UNCHECKED_CAST")
            propArr = kotlinProp.annotations
                .filter { it.annotationType() == annotationType }
                .toTypedArray() as Array<A>
        }
        if (propArr == null || propArr.isEmpty()) {
            return getterArr
        }
        @Suppress("UNCHECKED_CAST")
        val mergedArr = arrayOfNulls<Annotation>(propArr.size + getterArr.size) as Array<A>
        System.arraycopy(propArr, 0, mergedArr, 0, propArr.size)
        System.arraycopy(getterArr, 0, mergedArr, propArr.size, getterArr.size)
        return mergedArr
    }

    override val associationAnnotation: Annotation?
        get() = associationAnnotation0

    override val primaryAnnotationType: Class<out Annotation>
        get() = primaryAnnotationType0

    override val targetTransferMode: TargetTransferMode
        get() = targetTransferMode0

    override val isTransient: Boolean
        get() = transient0

    override fun hasTransientResolver(): Boolean = hasTransientResolver0

    override val isFormula: Boolean
        get() = formula0

    override val isDiscriminator: Boolean
        get() = primaryAnnotationType0 == Discriminator::class.java

    override fun isTargetForeignKeyReal(strategy: MetadataStrategy): Boolean =
        isTargetForeignKeyRealCache.get(strategy)

    private fun isTargetForeignKeyReal0(strategy: MetadataStrategy): Boolean {
        if (!isAssociation(TargetLevel.PERSISTENT)) {
            return false
        }
        val storage = getStorage<Storage>(strategy)
        if (storage == null) {
            val mappedBy = this.mappedBy
            if (mappedBy != null && !isRemote) {
                val mappedStorage = mappedBy.getStorage<Storage>(strategy)
                if (mappedStorage is MiddleTable) {
                    return mappedStorage.columnDefinition.isForeignKey
                }
            }
            return false
        }
        if (storage is MiddleTable) {
            return storage.targetColumnDefinition.isForeignKey
        }
        if (storage is ColumnDefinition) {
            return storage.isForeignKey
        }
        return false
    }

    override val sqlTemplate: SqlTemplate?
        get() = sqlTemplate0

    override val isView: Boolean
        get() = idViewBaseProp0 != null || manyToManyViewBaseProp0 != null

    override val idViewProp: ImmutableProp?
        get() {
            if (idViewPropResolved) {
                return idViewProp0
            }
            if (isAssociation(TargetLevel.ENTITY)) {
                for (otherProp in declaringType0.props.values) {
                    if (otherProp.idViewBaseProp === this) {
                        idViewProp0 = otherProp
                        break
                    }
                }
            }
            idViewPropResolved = true
            return idViewProp0
        }

    override val idViewBaseProp: ImmutableProp?
        get() {
            if (idViewBasePropResolved) {
                return idViewBaseProp0
            }
            META_LOCK.lock()
            try {
                if (idViewBasePropResolved) {
                    return idViewBaseProp0
                }
                val idView = getAnnotation(IdView::class.java)
                val baseProp: ImmutableProp?
                if (idView == null) {
                    baseProp = null
                } else {
                    if (isAssociation(TargetLevel.ENTITY)) {
                        throw ModelException(
                            "Illegal property \"" +
                                this +
                                "\", it is decorated by \"" +
                                IdView::class.java.name +
                                "\" so that it cannot be association"
                        )
                    }
                    val basePropName: String
                    if (idView.value.isEmpty()) {
                        basePropName = Utils.defaultViewBasePropName(
                            isReferenceList(TargetLevel.OBJECT) || isScalarList,
                            name0
                        ) ?: throw ModelException(
                            "Illegal property \"" +
                                this +
                                "\", it is decorated by \"" +
                                IdView::class.java.name +
                                "\" but the base property name cannot be determined automatically"
                        )
                    } else {
                        basePropName = idView.value
                    }
                    val resolved = declaringType0.props[basePropName]
                        ?: throw ModelException(
                            "Illegal property \"" +
                                this +
                                "\", it is decorated by \"" +
                                IdView::class.java.name +
                                "\" but there is not base property named \"" +
                                basePropName +
                                "\" in the type \"" +
                                declaringType0 +
                                "\""
                        )
                    if (resolved.isTransient) {
                        throw ModelException(
                            "Illegal property \"" +
                                this +
                                "\" is a scalar list property, it is decorated by \"" +
                                IdView::class.java.name +
                                "\" whose argument of that annotation is \"" +
                                basePropName +
                                "\" but the base property \"" +
                                resolved +
                                "\" is not a reference list property"
                        )
                    } else if (isScalarList && !resolved.isReferenceList(TargetLevel.ENTITY)) {
                        throw ModelException(
                            "Illegal property \"" +
                                this +
                                "\" is a scalar list property, it is decorated by \"" +
                                IdView::class.java.name +
                                "\" whose argument of that annotation is \"" +
                                basePropName +
                                "\" but the base property \"" +
                                resolved +
                                "\" is not a reference list property"
                        )
                    } else if (!isScalarList && !resolved.isReference(TargetLevel.ENTITY)) {
                        throw ModelException(
                            "Illegal property \"" +
                                this +
                                "\" is a scalar property, it is decorated by \"" +
                                IdView::class.java.name +
                                "\" whose argument of that annotation is \"" +
                                basePropName +
                                "\" but the base property \"" +
                                resolved +
                                "\" is not a reference property"
                        )
                    }
                    if (!Classes.matches(resolved.targetType!!.idProp!!.elementClass, elementClass0)) {
                        throw ModelException(
                            "Illegal property \"" +
                                this +
                                "\" is a scalar property, it is decorated by \"" +
                                IdView::class.java.name +
                                "\" whose argument of that annotation is \"" +
                                basePropName +
                                "\", the base property \"" +
                                resolved +
                                "\" return the entity type whose id is \"" +
                                resolved.targetType!!.idProp!!.elementClass +
                                "\" but the element type of the current property is \"" +
                                elementClass0 +
                                "\""
                        )
                    }
                    if (isNullable != resolved.isNullable) {
                        throw ModelException(
                            "Illegal property \"" +
                                this +
                                "\" is a scalar property, it is decorated by \"" +
                                IdView::class.java.name +
                                "\" whose argument of that annotation is \"" +
                                basePropName +
                                "\", but the nullity of current property does not equal to the nullity of the base property \"" +
                                resolved +
                                "\""
                        )
                    }
                    baseProp = resolved
                }
                idViewBaseProp0 = baseProp
                idViewBasePropResolved = true
                return baseProp
            } finally {
                META_LOCK.unlock()
            }
        }

    override val manyToManyViewBaseProp: ImmutableProp?
        get() {
            resolveManyToManyViewBaseProp()
            return manyToManyViewBaseProp0
        }

    override val manyToManyViewBaseDeeperProp: ImmutableProp?
        get() {
            resolveManyToManyViewBaseProp()
            return manyToManyViewBaseDeeperProp0
        }

    private fun resolveManyToManyViewBaseProp() {
        if (manyToManyViewBasePropResolved) {
            return
        }
        val manyToManyView = getAnnotation(ManyToManyView::class.java) ?: return
        val propName = manyToManyView.prop
        val prop = declaringType0.props[propName]
            ?: throw ModelException(
                "Illegal property \"" +
                    this +
                    "\", it is decorated by \"" +
                    ManyToManyView::class.java.name +
                    "\" but there is not base property named \"" +
                    propName +
                    "\" in the type \"" +
                    declaringType0 +
                    "\""
            )
        if (prop.getAnnotation(OneToMany::class.java) == null) {
            throw ModelException(
                "Illegal property \"" +
                    this +
                    "\", it is decorated by \"" +
                    ManyToManyView::class.java.name +
                    "\" with `prop` \"" +
                    propName +
                    "\", but prop \"" +
                    prop +
                    "\" in the type is not an one-to-many association"
            )
        }
        val middleType = prop.targetType!!
        val deeperPropName = manyToManyView.deeperProp
        val targetTypeProp = targetType
        val deeperProp: ImmutableProp
        if (deeperPropName.isEmpty()) {
            var found: ImmutableProp? = null
            for (middleProp in middleType.props.values) {
                if (middleProp.targetType === targetTypeProp &&
                    middleProp.getAnnotation(ManyToOne::class.java) != null
                ) {
                    if (found != null) {
                        throw ModelException(
                            "Illegal property \"" +
                                this +
                                "\", it is decorated by \"" +
                                ManyToManyView::class.java.name +
                                "\" but the middle entity has two many-to-one " +
                                "association properties pointing to target type: \"" +
                                found +
                                "\" and \"" +
                                middleProp +
                                "\", please specify \"deeperProp\" of \"" +
                                ManyToManyView::class.java.name +
                                "\" explicitly"
                        )
                    }
                    found = middleProp
                }
            }
            deeperProp = found ?: throw ModelException(
                "Illegal property \"" +
                    this +
                    "\", it is decorated by \"" +
                    ManyToManyView::class.java.name +
                    "\" but the middle entity \"" +
                    middleType +
                    "\" has no many-to-one " +
                    "association properties pointing to target type: "
            )
        } else {
            deeperProp = middleType.props[deeperPropName]
                ?: throw ModelException(
                    "Illegal property \"" +
                        this +
                        "\", it is decorated by \"" +
                        ManyToManyView::class.java.name +
                        "\" but there is not property \"" +
                        deeperPropName +
                        "\" in the middle entity type: " +
                        middleType
                )
        }
        if (deeperProp.getAnnotation(ManyToOne::class.java) == null ||
            deeperProp.targetType !== targetTypeProp
        ) {
            throw ModelException(
                "Illegal property \"" +
                    this +
                    "\", it is decorated by \"" +
                    ManyToManyView::class.java.name +
                    "\" but the deeper property \"" +
                    deeperProp +
                    "\" is not a many-to-one proerty pointing to the target type \"" +
                    targetTypeProp +
                    "\""
            )
        }
        manyToManyViewBaseProp0 = prop
        manyToManyViewBaseDeeperProp0 = deeperProp
        manyToManyViewBasePropResolved = true
    }

    override val converterMetadata: ConverterMetadata?
        get() {
            if (converterMetadataResolved) {
                return converterMetadata0
            }
            var metadata: ConverterMetadata? = null
            val baseProp = idViewBaseProp
            if (baseProp != null) {
                val baseMetadata = baseProp.targetType!!.idProp!!.converterMetadata
                metadata = if (baseMetadata != null && baseProp.isReferenceList(TargetLevel.ENTITY)) {
                    baseMetadata.toListMetadata()
                } else {
                    baseMetadata
                }
            } else {
                val jsonConverter = AnnotationUtils.getAnnotation(this, JsonConverter::class.java)
                if (jsonConverter != null) {
                    if (isAssociation(TargetLevel.OBJECT)) {
                        throw ModelException(
                            "Illegal property \"" +
                                this +
                                "\", it cannot be decorated by \"@" +
                                JsonConverter::class.java +
                                "\" because it is " +
                                (if (isReferenceList(TargetLevel.OBJECT)) "list" else "reference") +
                                " of immutable object"
                        )
                    }
                    if (AnnotationUtils.getAnnotation(this, JsonFormat::class.java) != null) {
                        throw ModelException(
                            "Illegal property \"" +
                                this +
                                "\", it cannot be decorated by both \"@" +
                                JsonConverter::class.java +
                                "\" and \"@" +
                                JsonFormat::class.java.name +
                                "\""
                        )
                    }
                    val md = ConverterMetadata.of(jsonConverter.value.java)
                    metadata = md
                    var genericReturnType: Type = javaGetter0.genericReturnType
                    if (genericReturnType is Class<*>) {
                        val type = genericReturnType
                        if (type.isPrimitive) {
                            genericReturnType = Classes.boxTypeOf(type)
                        }
                    }
                    if (md.sourceType != genericReturnType) {
                        throw ModelException(
                            "Illegal property \"" +
                                this +
                                "\", it cannot be decorated by @" +
                                JsonConverter::class.java.name +
                                ", the property type \"" +
                                javaGetter0.genericReturnType +
                                "\" does not match the source type \"" +
                                md.sourceType +
                                "\" of converter class \"" +
                                md.getConverter<Any?, Any?>().javaClass.name +
                                "\""
                        )
                    }
                }
            }
            converterMetadata0 = metadata
            converterMetadataResolved = true
            return metadata
        }

    override fun <S, T> getConverter(): Converter<S, T> = getConverter(false)

    override fun <S, T> getConverter(forList: Boolean): Converter<S, T> {
        var metadata = converterMetadata ?: return unsafeNull()
        if (forList) {
            metadata = metadata.toListMetadata()
        }
        return metadata.getConverter<S, T>()
    }

    override fun <S, T> getAssociatedIdConverter(forList: Boolean): Converter<S, T> {
        val target = targetType
        if (target == null) {
            throw IllegalStateException("The current property \"" + this + "\" is not association")
        }
        var metadata = target.idProp!!.converterMetadata ?: return unsafeNull()
        if (forList) {
            metadata = metadata.toListMetadata()
        }
        return metadata.getConverter<S, T>()
    }

    override val dissociateAction: DissociateAction
        get() = dissociateAction0

    override fun hasStorage(): Boolean = getStorageType() > 1

    override val isColumnDefinition: Boolean
        get() = getStorageType() == 2

    override val isMiddleTableDefinition: Boolean
        get() = getStorageType() == 3

    override val isRecursive: Boolean
        get() {
            val targetType = this.targetType
            return targetType != null && declaringType0.isAssignableFrom(targetType)
        }

    @Suppress("UNCHECKED_CAST")
    override fun <S : Storage> getStorage(strategy: MetadataStrategy): S {
        if (getStorageType() <= 1) {
            return unsafeNull()
        }
        return storageCache.get(strategy) as S
    }

    private fun getStorageType(): Int {
        var type = storageType
        if (type == 0) {
            META_LOCK.lock()
            try {
                type = storageType
                if (type == 0) {
                    val result: Int
                    if (isTransient ||
                        isFormula ||
                        dependencies.isNotEmpty() ||
                        sqlTemplate0 is JoinTemplate ||
                        mappedBy != null
                    ) {
                        result = 1
                    } else if (associationAnnotation0 !is ManyToMany &&
                        getAnnotation(JoinTable::class.java) == null
                    ) {
                        result = 2
                    } else {
                        result = 3
                    }
                    storageType = result
                    type = result
                }
            } finally {
                META_LOCK.unlock()
            }
        }
        return type
    }

    override val isId: Boolean
        get() = this === declaringType0.idProp || original0?.isId == true

    override val isVersion: Boolean
        get() = this === declaringType0.versionProp || original0?.isVersion == true

    override val isLogicalDeleted: Boolean
        get() {
            val info = declaringType0.logicalDeletedInfo
            return info != null && info.prop === this || original0?.isLogicalDeleted == true
        }

    override val targetType: ImmutableType
        get() {
            if (targetTypeResolved) {
                return targetType0 ?: unsafeNull()
            }
            META_LOCK.lock()
            try {
                if (targetTypeResolved) {
                    return targetType0 ?: unsafeNull()
                }
                if (isAssociation(TargetLevel.OBJECT)) {
                    val resolved = Metadata.tryGet(elementClass0) as ImmutableTypeImpl?
                        ?: throw ModelException(
                            "Cannot resolve target type of \"" +
                                this +
                                "\""
                        )
                    targetType0 = resolved
                    if (sqlTemplate0 != null &&
                        declaringType0.isEntity &&
                        declaringType0.microServiceName != resolved.microServiceName
                    ) {
                        throw ModelException(
                            "Illegal association property \"" +
                                this +
                                "\", it is is remote association so that it cannot be decorated by \"@" +
                                JoinSql::class.java.name +
                                "\""
                        )
                    }
                }
                targetTypeResolved = true
                return targetType0 ?: unsafeNull()
            } finally {
                META_LOCK.unlock()
            }
        }

    override val orderedItems: List<OrderedItem>
        get() {
            val cached = orderedItems0
            if (cached != null) {
                return cached
            }
            META_LOCK.lock()
            try {
                val existing = orderedItems0
                if (existing != null) {
                    return existing
                }
                var orderedProps: Array<OrderedProp>? = null
                if (isReferenceList(TargetLevel.PERSISTENT)) {
                    val oneToMany = getAnnotation(OneToMany::class.java)
                    if (oneToMany != null) {
                        orderedProps = oneToMany.orderedProps
                    } else {
                        val manyToMany = getAnnotation(ManyToMany::class.java)
                        if (manyToMany != null) {
                            orderedProps = manyToMany.orderedProps
                        }
                    }
                }
                val result: List<OrderedItem>
                val orderedProps0 = orderedProps
                if (orderedProps0 == null || orderedProps0.isEmpty()) {
                    result = Collections.emptyList()
                } else {
                    val targetType = this.targetType!!
                    val map = LinkedHashMap<String, OrderedItem>((orderedProps0.size * 4 + 2) / 3)
                    for (orderedProp in orderedProps0) {
                        if (map.containsKey(orderedProp.value)) {
                            throw ModelException(
                                "Illegal property \"" +
                                    this +
                                    "\", duplicated ordered property \"" +
                                    orderedProp.value +
                                    "\""
                            )
                        }
                        val prop = targetType.props[orderedProp.value]
                            ?: throw ModelException(
                                "Illegal property \"" +
                                    this +
                                    "\", the ordered property \"" +
                                    orderedProp.value +
                                    "\" is not declared in target type \"" +
                                    targetType +
                                    "\""
                            )
                        if (!prop.isScalar(TargetLevel.PERSISTENT)) {
                            throw ModelException(
                                "Illegal property \"" +
                                    this +
                                    "\", the ordered property \"" +
                                    prop +
                                    "\" is not scalar field"
                            )
                        }
                        map[orderedProp.value] = OrderedItem(
                            prop,
                            orderedProp.desc,
                            orderedProp.nullsOrder
                        )
                    }
                    result = Collections.unmodifiableList(ArrayList(map.values))
                }
                orderedItems0 = result
                return result
            } finally {
                META_LOCK.unlock()
            }
        }

    override val mappedBy: ImmutableProp?
        get() {
            if (mappedByResolved) {
                return mappedBy0
            }
            META_LOCK.lock()
            try {
                if (mappedByResolved) {
                    return mappedBy0
                }
                var resolvedProp: ImmutableProp? = null
                if (isAssociation(TargetLevel.ENTITY)) {
                    val mappedByName = getMappedByValue()
                    if (mappedByName.isNotEmpty()) {
                        val resolved = targetType!!.props[mappedByName]
                            ?: throw ModelException(
                                "Cannot resolve the mappedBy property name \"" +
                                    mappedByName +
                                    "\" for property \"" +
                                    this +
                                    "\""
                            )
                        if (!resolved.hasStorage() && resolved.sqlTemplate !is JoinTemplate) {
                            throw ModelException(
                                "The property \"" +
                                    resolved +
                                    "\" is illegal, it's not persistence property so that " +
                                    "\"" +
                                    this +
                                    "\" cannot reference it by \"mappedBy\""
                            )
                        }
                        val resolvedAssociationAnnotation = resolved.associationAnnotation
                            ?: throw ModelException(
                                "Illegal property \"" +
                                    this +
                                    "\", " +
                                    "because its \"mappedBy\" property \"" +
                                    resolved +
                                    "\" is not association property"
                            )
                        val associationAnnotation = associationAnnotation0!!
                        if (resolvedAssociationAnnotation.annotationType() == OneToOne::class.java &&
                            associationAnnotation.annotationType() != OneToOne::class.java
                        ) {
                            throw ModelException(
                                "Illegal property \"" +
                                    this +
                                    "\", it must be one-to-one property " +
                                    "because its \"mappedBy\" property \"" +
                                    resolved +
                                    "\" is one-to-one property"
                            )
                        }
                        if (resolvedAssociationAnnotation.annotationType() == ManyToOne::class.java &&
                            associationAnnotation.annotationType() != OneToMany::class.java
                        ) {
                            throw ModelException(
                                "Illegal property \"" +
                                    this +
                                    "\", it must be one-to-one property " +
                                    "because its \"mappedBy\" property \"" +
                                    resolved +
                                    "\" is one-to-one property"
                            )
                        }
                        if (resolved.isReferenceList(TargetLevel.PERSISTENT) &&
                            associationAnnotation.annotationType() != ManyToMany::class.java
                        ) {
                            throw ModelException(
                                "Illegal property \"" +
                                    this +
                                    "\", it must be many-to-many property " +
                                    "because its \"mappedBy\" property \"" +
                                    resolved +
                                    "\" is list"
                            )
                        }
                        (resolved as ImmutablePropImpl).acceptMappedBy(this)
                        resolvedProp = resolved
                    }
                }
                mappedBy0 = resolvedProp
                mappedByResolved = true
                return resolvedProp
            } finally {
                META_LOCK.unlock()
            }
        }

    fun getMappedByValue(): String {
        var mappedBy = ""
        val oneToOne = getAnnotation(OneToOne::class.java)
        if (oneToOne != null) {
            mappedBy = oneToOne.mappedBy
        }
        if (mappedBy.isEmpty()) {
            val oneToMany = getAnnotation(OneToMany::class.java)
            if (oneToMany != null) {
                mappedBy = oneToMany.mappedBy
            }
            if (mappedBy.isEmpty()) {
                val manyToMany = getAnnotation(ManyToMany::class.java)
                if (manyToMany != null) {
                    mappedBy = manyToMany.mappedBy
                }
            }
        }
        return mappedBy
    }

    private fun acceptMappedBy(prop: ImmutableProp) {
        val acceptedMappedBy = acceptedMappedBy0
        if (acceptedMappedBy != null) {
            if (acceptedMappedBy.toOriginal() === prop.toOriginal()) {
                if (!acceptedMappedBy.declaringType.isEntity && prop.declaringType.isEntity) {
                    acceptedMappedBy0 = prop
                }
                return
            }
            throw ModelException(
                "Both `" +
                    acceptedMappedBy +
                    "` and `" +
                    prop +
                    "` use `mappedBy` to reference `" +
                    this +
                    "`"
            )
        }
        acceptedMappedBy0 = prop
    }

    override val opposite: ImmutableProp?
        get() {
            if (oppositeResolved) {
                return opposite0
            }
            META_LOCK.lock()
            try {
                if (oppositeResolved) {
                    return opposite0
                }
                if (isAssociation(TargetLevel.PERSISTENT)) {
                    if (!declaringType0.isEntity) {
                        throw UnsupportedOperationException(
                            "Cannot access the `opposite` of \"" +
                                this +
                                "\" because it is not declared in entity"
                        )
                    }
                    var value = mappedBy
                    if (value == null) {
                        for (backProp in targetType!!.props.values) {
                            if (backProp.mappedBy === this) {
                                value = backProp
                                break
                            }
                        }
                    }
                    opposite0 = value
                }
                oppositeResolved = true
                return opposite0
            } finally {
                META_LOCK.unlock()
            }
        }

    override val real: ImmutableProp
        get() = mappedBy ?: this

    override val dependencies: List<Dependency>
        get() {
            val cached = dependencies0
            if (cached != null) {
                return cached
            }
            META_LOCK.lock()
            try {
                val existing = dependencies0
                if (existing != null) {
                    return existing
                }
                val result = Collections.unmodifiableList(getDependenciesImpl(LinkedList()))
                dependencies0 = result
                return result
            } finally {
                META_LOCK.unlock()
            }
        }

    override val propsDependOnSelf: List<ImmutableProp>
        get() {
            val cached = propsDependOnSelf0
            if (cached != null) {
                return cached
            }
            META_LOCK.lock()
            try {
                val existing = propsDependOnSelf0
                if (existing != null) {
                    return existing
                }
                val list = ArrayList<ImmutableProp>()
                for (prop in declaringType0.props.values) {
                    if (prop !== this && prop.dependencies.any { it.props[0] === this }) {
                        list.add(prop)
                    }
                }
                val result = Collections.unmodifiableList(list)
                propsDependOnSelf0 = result
                return result
            } finally {
                META_LOCK.unlock()
            }
        }

    override val defaultValueRef: Ref<Any>?
        get() = getDefaultValueRef(null)

    override fun getDefaultValueRef(jsonCodec: JsonCodec?): Ref<Any>? {
        val ref = getDefaultLiteralRef()
        val value = ref?.value
        if (value !is MetadataLiterals.JsonLiteral) {
            return ref
        }
        val literal = value
        val parsed: Ref<Any>? = if (jsonCodec == null) {
            unsafeCast(literal.defaultValue())
        } else {
            unsafeCast(Ref.of<Any?>(literal.read(jsonCodec)))
        }
        return if (parsed === NIL_REF) null else parsed
    }

    override fun hasDefaultValue(): Boolean = getDefaultLiteralRef() != null

    private fun getDefaultLiteralRef(): Ref<Any>? {
        val cached = defaultLiteralRef0
        if (cached != null) {
            return if (cached === NIL_REF) null else cached
        }
        META_LOCK.lock()
        try {
            val existing = defaultLiteralRef0
            if (existing != null) {
                return if (existing === NIL_REF) null else existing
            }
            val version = getAnnotation(Version::class.java)
            val dft = getAnnotation(Default::class.java)
            val databaseDefault = getAnnotation(DatabaseDefault::class.java)
            if (dft != null && databaseDefault != null) {
                throwIllegalDefaultConflict()
            }
            val ref: Ref<Any>
            if (version != null) {
                if (databaseDefault != null) {
                    throwIllegalDatabaseDefaultValue()
                }
                val value: Any? = if (dft == null) {
                    0
                } else {
                    MetadataLiterals.parse(genericType0, isNullable, dft.value)
                }
                ref = Ref.of<Any>(value)
            } else if (databaseDefault != null) {
                validateDatabaseDefaultValue()
                ref = NIL_REF
            } else if (dft == null || dft.value.isEmpty()) {
                if (isLogicalDeleted) {
                    val info = declaringType0.logicalDeletedInfo
                    assert(info != null)
                    ref = Ref.of<Any>(info!!.allocateInitializedValue())
                } else {
                    ref = NIL_REF
                }
            } else {
                if (isId) {
                    throw ModelException(
                        "Illegal property \"" +
                            this +
                            "\", the id property cannot be decorated by \"@" +
                            Default::class.java.name +
                            "\""
                    )
                }
                if (isReferenceList(TargetLevel.ENTITY)) {
                    throw ModelException(
                        "Illegal property \"" +
                            this +
                            "\", the association property cannot be decorated by \"@" +
                            Default::class.java.name +
                            "\""
                    )
                }
                if (isEmbedded(EmbeddedLevel.BOTH)) {
                    throw ModelException(
                        "Illegal property \"" +
                            this +
                            "\", the embedded property cannot be decorated by \"@" +
                            Default::class.java.name +
                            "\""
                    )
                }
                if (isFormula) {
                    throw ModelException(
                        "Illegal property \"" +
                            this +
                            "\", the formula property cannot be decorated by \"@" +
                            Default::class.java.name +
                            "\""
                    )
                }
                if (isTransient) {
                    throw ModelException(
                        "Illegal property \"" +
                            this +
                            "\", the tranisent property cannot be decorated by \"@" +
                            Default::class.java.name +
                            "\""
                    )
                }
                if (idViewBaseProp != null || manyToManyViewBaseProp != null) {
                    throw ModelException(
                        "Illegal property \"" +
                            this +
                            "\", the view property cannot be decorated by \"@" +
                            Default::class.java.name +
                            "\""
                    )
                }
                val value = MetadataLiterals.parse(genericType0, isNullable, dft.value)
                ref = Ref.of<Any>(value)
            }
            defaultLiteralRef0 = ref
            return if (ref === NIL_REF) null else ref
        } finally {
            META_LOCK.unlock()
        }
    }

    override fun hasDatabaseDefaultValue(): Boolean {
        if (getAnnotation(DatabaseDefault::class.java) == null) {
            return original0?.hasDatabaseDefaultValue() == true
        }
        if (getAnnotation(Default::class.java) != null) {
            throwIllegalDefaultConflict()
        }
        validateDatabaseDefaultValue()
        return true
    }

    private fun throwIllegalDefaultConflict() {
        throw ModelException(
            "Illegal property \"" +
                this +
                "\", the property cannot be decorated by both \"@" +
                Default::class.java.name +
                "\" and \"@" +
                DatabaseDefault::class.java.name +
                "\""
        )
    }

    private fun validateDatabaseDefaultValue() {
        if (isId ||
            getAnnotations(Key::class.java).isNotEmpty() ||
            getAnnotation(Keys::class.java) != null ||
            isVersion ||
            isLogicalDeleted ||
            isAssociation(TargetLevel.ENTITY) ||
            isEmbedded(EmbeddedLevel.BOTH) ||
            isFormula ||
            isTransient ||
            isView ||
            !isColumnDefinition
        ) {
            throwIllegalDatabaseDefaultValue()
        }
    }

    private fun throwIllegalDatabaseDefaultValue() {
        throw ModelException(
            "Illegal property \"" +
                this +
                "\", the property decorated by \"@" +
                DatabaseDefault::class.java.name +
                "\" must be a scalar column property " +
                "and cannot be id, key, version, logical deleted, " +
                "association, embedded, formula, transient or view"
        )
    }

    override val isExcludedFromAllScalars: Boolean
        get() {
            val cached = isExcludedFromAllScalarsRef0
            if (cached != null) {
                return cached
            }
            META_LOCK.lock()
            try {
                val existing = isExcludedFromAllScalarsRef0
                if (existing != null) {
                    return existing
                }
                var excluded = false
                val kotlinProp = kotlinProp0
                if (kotlinProp != null) {
                    excluded = kotlinProp.annotations.any {
                        it.annotationType() == ExcludeFromAllScalars::class.java
                    }
                }
                if (!excluded) {
                    excluded = javaGetter0.isAnnotationPresent(ExcludeFromAllScalars::class.java)
                }
                isExcludedFromAllScalarsRef0 = excluded
                return excluded
            } finally {
                META_LOCK.unlock()
            }
        }

    override val isRemote: Boolean
        get() {
            val cached = isRemote0
            if (cached != null) {
                return cached
            }
            META_LOCK.lock()
            try {
                val existing = isRemote0
                if (existing != null) {
                    return existing
                }
                val remote: Boolean
                if (isAssociation(TargetLevel.ENTITY)) {
                    remote = declaringType0.microServiceName != targetType!!.microServiceName
                    if (remote && sqlTemplate0 != null) {
                        throw ModelException(
                            "Illegal property \"" +
                                this +
                                "\", remote association(micro-service names of declaring type and target type " +
                                "are different) cannot be decorated by \"@" +
                                JoinSql::class.java.name +
                                "\""
                        )
                    }
                } else {
                    remote = false
                }
                isRemote0 = remote
                return remote
            } finally {
                META_LOCK.unlock()
            }
        }

    override fun toOriginal(): ImmutableProp = original0 ?: this

    private fun getDependenciesImpl(stack: LinkedList<ImmutableProp>): List<Dependency> {
        val cached = dependencies0
        if (cached != null) {
            return cached
        }
        META_LOCK.lock()
        try {
            val existing = dependencies0
            if (existing != null) {
                return existing
            }
            val list = ArrayList<Dependency>()
            val formula = getAnnotation(Formula::class.java)
            if (formula != null) {
                val arr = formula.dependencies
                if (arr.isNotEmpty()) {
                    stack.push(this)
                    try {
                        for (dependency in arr) {
                            list.add(createFormulaDependency(stack, this, dependency))
                        }
                    } finally {
                        stack.pop()
                    }
                }
            } else if (idViewBaseProp != null) {
                list.add(Dependency(Collections.singletonList(idViewBaseProp!!)))
            } else if (manyToManyViewBaseProp != null) {
                list.add(
                    Dependency(
                        manyToManyViewBaseProp!!,
                        manyToManyViewBaseDeeperProp!!
                    )
                )
            }
            return list
        } finally {
            META_LOCK.unlock()
        }
    }

    fun getOriginal(): ImmutableProp? = original0

    override fun hashCode(): Int =
        declaringType0.hashCode() xor System.identityHashCode(original0 ?: this)

    override fun equals(other: Any?): Boolean {
        if (other !is ImmutablePropImpl) {
            return false
        }
        return declaringType0 === other.declaringType0 &&
            (original0 ?: this) === (other.original0 ?: other)
    }

    override fun toString(): String = declaringType0.toString() + '.' + name0

    private companion object {

        private val DOT_PATTERN = Pattern.compile("\\.")

        private val EMPTY_ANNOTATIONS = emptyArray<Annotation>()

        private val META_LOCK: Lock = ReentrantLock()

        private val NIL_REF: Ref<Any> = Ref.of<Any>(null)

        private fun createFormulaDependency(
            stack: LinkedList<ImmutableProp>,
            formulaProp: ImmutableProp,
            dependency: String
        ): Dependency {
            val propNames = DOT_PATTERN.split(dependency)
            val len = propNames.size
            val props = ArrayList<ImmutableProp>(len)
            var declaringType: ImmutableType? = formulaProp.declaringType
            for (i in 0 until len) {
                val propName = propNames[i]
                val prop = declaringType!!.props[propName]
                    ?: throw ModelException(
                        "Illegal property \"" +
                            formulaProp +
                            "\", its dependency \"" +
                            dependency +
                            "\" cannot be resolved because there is no property \"" +
                            propName +
                            "\" in the type \"" +
                            declaringType +
                            "\""
                    )
                if (stack.contains(prop)) {
                    throw ModelException(
                        "Illegal entity type \"" +
                            declaringType +
                            "\", dependency cycle has been found: " +
                            stack
                    )
                }
                val targetType = prop.targetType
                if (i + 1 == len) {
                    val isValid = prop.isFormula ||
                        len > 1 ||
                        prop.hasStorage() ||
                        prop.isReferenceList(TargetLevel.PERSISTENT)
                    if (!isValid) {
                        throw ModelException(
                            "Illegal property \"" +
                                formulaProp +
                                "\", its dependency property \"" +
                                prop +
                                "\" must be column-mapped property or another formula property"
                        )
                    }
                } else if (targetType == null) {
                    throw ModelException(
                        "Illegal property \"" +
                            formulaProp +
                            "\", its dependency \"" +
                            dependency +
                            "\" cannot be resolved because the property \"" +
                            prop +
                            "\" is not last property but it is neither association nor embedded property"
                    )
                }
                if (prop.isFormula) {
                    if (prop.sqlTemplate is FormulaTemplate) {
                        throw ModelException(
                            "Illegal property \"" +
                                formulaProp +
                                "\", it is an abstract formula property based on SQL exception but " +
                                "its dependency property \"" +
                                prop +
                                "\" is another formula property" +
                                "(This is only allowed for non-abstract formula property " +
                                "based on java/kotlin expression)"
                        )
                    }
                    // Deeper check to find dependency cycle
                    (prop as ImmutablePropImpl).getDependenciesImpl(stack)
                }
                props.add(prop)
                declaringType = targetType
            }
            return Dependency(props)
        }

        private fun elementClass(type: Type, defaultType: Class<*>): Class<*> {
            if (type is ParameterizedType) {
                val arguments = type.actualTypeArguments
                if (arguments.isNotEmpty()) {
                    return rawClass(arguments[0])
                }
            }
            return defaultType
        }

        private fun rawClass(type: Type): Class<*> {
            if (type is Class<*>) {
                return type
            }
            if (type is ParameterizedType) {
                return rawClass(type.rawType)
            }
            if (type is GenericArrayType) {
                val componentType = rawClass(type.genericComponentType)
                return java.lang.reflect.Array.newInstance(componentType, 0).javaClass
            }
            if (type is TypeVariable<*>) {
                val bounds = type.bounds
                return if (bounds.isEmpty()) Any::class.java else rawClass(bounds[0])
            }
            if (type is WildcardType) {
                val upperBounds = type.upperBounds
                return if (upperBounds.isEmpty()) Any::class.java else rawClass(upperBounds[0])
            }
            return Any::class.java
        }
    }
}

@Suppress("UNCHECKED_CAST")
private fun <T> unsafeCast(value: Any?): T = value as T
