package org.babyfish.jimmer.meta.impl

import kotlin.jvm.internal.ClassBasedDeclarationContainer
import kotlin.reflect.KClass
import org.babyfish.jimmer.Draft
import org.babyfish.jimmer.Immutable
import org.babyfish.jimmer.View
import org.babyfish.jimmer.meta.*
import org.babyfish.jimmer.meta.spi.ImmutableTypeImplementor
import org.babyfish.jimmer.runtime.DraftContext
import org.babyfish.jimmer.sql.*
import org.babyfish.jimmer.sql.meta.MetadataStrategy
import org.babyfish.jimmer.sql.meta.impl.MetaCache
import java.util.Collections
import java.util.HashMap
import java.util.HashSet
import java.util.LinkedHashMap
import java.util.LinkedHashSet
import java.util.concurrent.ConcurrentHashMap
import java.util.function.BiFunction

@JvmSuppressWildcards
class ImmutableTypeImpl : AbstractImmutableTypeImpl, ImmutableTypeImplementor {

    override val javaClass: Class<*>

    override val isEntity: Boolean

    override val isMappedSuperclass: Boolean

    override val isEmbeddable: Boolean

    override val immutableAnnotation: Annotation?

    override val primarySuperType: ImmutableType?

    override val superTypes: Set<ImmutableType>

    override val inheritanceRoot: ImmutableType?

    private val declaredInheritance: Inheritance?

    override val isInstantiable: Boolean

    private var declaredInheritanceInfo: InheritanceInfo? = null

    /*
     * TODO(inheritance): Replace this lazy runtime registry with a frozen
     * metadata lifecycle. The long-term model should build the full model
     * scope, resolve all derived-type graphs and discriminator maps once, and
     * publish immutable snapshots instead of accepting late derived-type
     * registration.
     */
    private val directDerivedTypeMap = ConcurrentHashMap<ImmutableTypeImpl, Set<ImmutableType>>()

    private val discriminatorValueTypeMap = ConcurrentHashMap<String, ImmutableType>()

    private val draftFactoryValue: BiFunction<DraftContext, Any?, Draft>?

    override val microServiceName: String

    private val tableNameCache: MetaCache<String> = MetaCache { getTableName0(it) }

    private var kotlinClass: KClass<*>? = null

    private var allTypes0: Set<ImmutableType>? = null

    private lateinit var declaredProps0: Map<String, ImmutableProp>

    private lateinit var props0: Map<String, ImmutableProp>

    private var propArr0: Array<ImmutableProp>? = null

    private var embeddedPaths0: Map<String, List<ImmutableProp>>? = null

    private var entityProps0: Map<String, ImmutableProp>? = null

    private var selectableProps0: Map<String, ImmutableProp>? = null

    private var selectableScalarProps0: Map<String, ImmutableProp>? = null

    private var selectableReferenceProps0: Map<String, ImmutableProp>? = null

    private var objectCacheProps0: Map<String, ImmutableProp>? = null

    private var referenceProps0: Map<String, ImmutableProp>? = null

    private var idProp0: ImmutableProp? = null

    private var versionProp0: ImmutableProp? = null

    private var declaredLogicalDeletedInfo0: LogicalDeletedInfo? = null

    private var logicalDeletedInfo0: LogicalDeletedInfo? = null

    private var keyMatcher0: KeyMatcher = KeyMatcher.EMPTY

    private var mappedIds0: List<MappedId>? = null

    private var mappedIdProps0: Set<ImmutableProp>? = null

    private var fakeUpdateProp0: ImmutableProp? = null

    private var typeCacheSlotCount0: Int = 0

    private var propCacheSlotCount0: Int = 0

    constructor(
        javaClass: Class<*>,
        superTypes: Set<ImmutableType>,
        draftFactory: BiFunction<DraftContext, Any?, Draft>?
    ) {
        var sqlAnnotation: Annotation? = null
        for (sqlAnnotationType in SQL_ANNOTATION_TYPES) {
            val anno = javaClass.getAnnotation(sqlAnnotationType)
            if (anno != null) {
                if (sqlAnnotation != null) {
                    throw ModelException(
                        "Illegal type \"" +
                            javaClass.name +
                            "\", it cannot be decorated by both @" +
                            sqlAnnotation.annotationType().name +
                            " and @" +
                            anno.annotationType().name
                    )
                }
                sqlAnnotation = anno
            }
        }
        if (sqlAnnotation != null) {
            this.immutableAnnotation = sqlAnnotation!!
        } else {
            this.immutableAnnotation = javaClass.getAnnotation(Immutable::class.java)
                ?: throw ModelException(
                    "Illegal type \"" +
                        javaClass.name +
                        "\", it is not immutable type"
                )
        }

        this.javaClass = javaClass
        val primarySuperType0 = superTypes.firstOrNull { !it.isMappedSuperclass }
        this.primarySuperType = primarySuperType0
        this.superTypes = Collections.unmodifiableSet(superTypes)
        this.draftFactoryValue = draftFactory

        this.isEntity = immutableAnnotation is Entity
        this.isMappedSuperclass = immutableAnnotation is MappedSuperclass
        this.isEmbeddable = immutableAnnotation is Embeddable

        val discriminatorValue = javaClass.getAnnotation(DiscriminatorValue::class.java)
        val inheritanceRoot0: ImmutableType?
        val inherited: Inheritance?
        val instantiable0: Boolean
        if (isEntity) {
            val inheritance = javaClass.getAnnotation(Inheritance::class.java)
            if (primarySuperType0 != null && primarySuperType0.isEntity) {
                if (inheritance != null) {
                    throw ModelException(
                        "Illegal type \"" +
                            javaClass.name +
                            "\", @" +
                            Inheritance::class.java.name +
                            " can only be declared by inheritance root type"
                    )
                }
                inheritanceRoot0 = primarySuperType0.inheritanceRoot
                if (inheritanceRoot0 == null) {
                    throw ModelException(
                        "Illegal type \"" +
                            javaClass.name +
                            "\", it cannot inherit entity type \"" +
                            primarySuperType0 +
                            "\" because the super type is not an inheritance root"
                    )
                }
                inherited = null
            } else if (inheritance != null) {
                inheritanceRoot0 = this
                if (inheritance.strategy != InheritanceType.JOINED &&
                    inheritance.joinedTableDissociateAction != JoinedTableDissociateAction.DELETE
                ) {
                    throw ModelException(
                        "Illegal type \"" +
                            javaClass.name +
                            "\", the `joinedTableDissociateAction` of @" +
                            Inheritance::class.java.name +
                            " can only be \"" +
                            JoinedTableDissociateAction.LAX +
                            "\" when the inheritance strategy is \"" +
                            InheritanceType.JOINED +
                            "\""
                    )
                }
                inherited = inheritance
            } else {
                if (discriminatorValue != null) {
                    throw ModelException(
                        "Illegal type \"" +
                            javaClass.name +
                            "\", discriminator annotations can only be declared by inheritance entity types"
                    )
                }
                inheritanceRoot0 = null
                inherited = null
            }
            instantiable0 = determineInstantiable(javaClass, inheritanceRoot0)
            if (!instantiable0 && discriminatorValue != null) {
                throw ModelException(
                    "Illegal type \"" +
                        javaClass.name +
                        "\", @" +
                        DiscriminatorValue::class.java.name +
                        " can only be declared by instantiable inheritance entity types"
                )
            }
        } else {
            if (javaClass.isAnnotationPresent(Inheritance::class.java)) {
                throw ModelException(
                    "Illegal type \"" +
                        javaClass.name +
                        "\", @" +
                        Inheritance::class.java.name +
                        " can only be declared by entity type"
                )
            }
            if (javaClass.isAnnotationPresent(DiscriminatorValue::class.java)) {
                throw ModelException(
                    "Illegal type \"" +
                        javaClass.name +
                        "\", discriminator annotations can only be declared by entity type"
                )
            }
            inheritanceRoot0 = null
            inherited = null
            instantiable0 = false
        }
        this.inheritanceRoot = inheritanceRoot0
        this.declaredInheritance = inherited
        this.isInstantiable = instantiable0

        this.microServiceName = when {
            isEntity -> javaClass.getAnnotation(Entity::class.java)!!.microServiceName
            isMappedSuperclass -> javaClass.getAnnotation(MappedSuperclass::class.java)!!.microServiceName
            else -> ""
        }
    }

    constructor(
        kotlinClass: KClass<*>,
        superTypes: Set<ImmutableType>,
        draftFactory: BiFunction<DraftContext, Any?, Draft>?
    ) : this(
        (kotlinClass as ClassBasedDeclarationContainer).jClass,
        superTypes,
        draftFactory
    ) {
        this.kotlinClass = kotlinClass
    }

    override val cacheOwnerType: ImmutableType
        get() = this

    override val typeCacheSlot: Int
        get() = 0

    override val typeCacheSlotCount: Int
        get() = typeCacheSlotCount0

    override val propCacheSlotCount: Int
        get() = propCacheSlotCount0

    override val isKotlinClass: Boolean
        get() = kotlinClass != null

    fun getKotlinClass(): KClass<*>? = kotlinClass

    override fun isAssignableFrom(type: ImmutableType): Boolean =
        javaClass.isAssignableFrom(type.javaClass)

    override val allTypes: Set<ImmutableType>
        get() {
            val cached = allTypes0
            if (cached != null) {
                return cached
            }
            val newAll = LinkedHashSet<ImmutableType>()
            collectAllSuperTypes(newAll)
            val result = Collections.unmodifiableSet(newAll)
            allTypes0 = result
            return result
        }

    override val inheritanceInfo: InheritanceInfo?
        get() {
            val root = inheritanceRoot ?: return null
            return if (root === this) declaredInheritanceInfo else root.inheritanceInfo
        }

    override val directDerivedTypes: Set<ImmutableType>
        get() {
            val root = inheritanceRoot
            val rootType: ImmutableTypeImpl = if (root != null) root as ImmutableTypeImpl else this
            val directDerivedTypes = rootType.directDerivedTypeMap[this]
            return directDerivedTypes ?: Collections.emptySet()
        }

    override val allDerivedTypes: Set<ImmutableType>
        get() {
            val all = LinkedHashSet<ImmutableType>()
            collectAllDerivedTypes(all)
            return Collections.unmodifiableSet(all)
        }

    fun registerDerivedType(superType: ImmutableTypeImpl, type: ImmutableTypeImpl) {
        val value = type.discriminatorValue
        if (value != null) {
            if (value == discriminatorValue) {
                throw ModelException(
                    "Illegal type \"" +
                        type +
                        "\", its discriminator value \"" +
                        value +
                        "\" is already used by \"" +
                        this +
                        "\""
                )
            }
            val conflictType = discriminatorValueTypeMap.putIfAbsent(value, type)
            if (conflictType != null && conflictType !== type) {
                throw ModelException(
                    "Illegal type \"" +
                        type +
                        "\", its discriminator value \"" +
                        value +
                        "\" is already used by \"" +
                        conflictType +
                        "\""
                )
            }
        }
        directDerivedTypeMap.compute(superType) { _, oldDirectDerivedTypes ->
            if (oldDirectDerivedTypes != null && oldDirectDerivedTypes.contains(type)) {
                return@compute oldDirectDerivedTypes
            }
            val newDirectDerivedTypes = LinkedHashSet<ImmutableType>()
            if (oldDirectDerivedTypes != null) {
                newDirectDerivedTypes.addAll(oldDirectDerivedTypes)
            }
            newDirectDerivedTypes.add(type)
            Collections.unmodifiableSet(newDirectDerivedTypes)
        }
    }

    private fun collectAllDerivedTypes(all: MutableSet<ImmutableType>) {
        for (derivedType in directDerivedTypes) {
            if (all.add(derivedType)) {
                (derivedType as ImmutableTypeImpl).collectAllDerivedTypes(all)
            }
        }
    }

    override val discriminatorValue: String?
        get() {
            if (!isInstantiable || inheritanceRoot == null) {
                return null
            }
            val value = javaClass.getAnnotation(DiscriminatorValue::class.java)
            return value?.value ?: javaClass.simpleName
        }

    private fun collectAllSuperTypes(allSuperTypes: MutableSet<ImmutableType>) {
        allSuperTypes.add(this)
        for (superType in superTypes) {
            (superType as ImmutableTypeImpl).collectAllSuperTypes(allSuperTypes)
        }
    }

    override val draftFactory: BiFunction<DraftContext, Any?, Draft>
        get() = unsafeCast(draftFactoryValue)

    override val declaredProps: Map<String, ImmutableProp>
        get() = declaredProps0

    override val idProp: ImmutableProp
        get() = idProp0 ?: unsafeNull()

    fun setIdProp(idProp: ImmutableProp) {
        var prop = idProp
        if (prop.declaringType !== this) {
            prop = getProp(prop.name)
        }
        if (prop.isEmbedded(EmbeddedLevel.SCALAR)) {
            validateEmbeddedIdType(prop.targetType!!, null)
        }
        idProp0 = prop
    }

    override val versionProp: ImmutableProp?
        get() = versionProp0

    fun setVersionProp(versionProp: ImmutableProp?) {
        versionProp0 = if (versionProp != null && versionProp.declaringType !== this) {
            getProp(versionProp.name)
        } else {
            versionProp
        }
    }

    private fun validateVersionInheritance() {
        val root = inheritanceRoot
        if (root == null || root === this) {
            return
        }
        val rootVersionProp = root.versionProp
        for (prop in props.values) {
            if (prop.isVersion &&
                (rootVersionProp == null || prop.toOriginal() !== rootVersionProp.toOriginal())
            ) {
                throw ModelException(
                    "Illegal type \"" + javaClass.name +
                        "\", @Version must be declared or inherited by inheritance root type \"" +
                        root.javaClass.name +
                        "\"; it cannot be introduced by derived type \"" + javaClass.name + "\""
                )
            }
        }
    }

    override val declaredLogicalDeletedInfo: LogicalDeletedInfo?
        get() = declaredLogicalDeletedInfo0

    fun setDeclaredLogicalDeletedInfo(declaredLogicalDeletedInfo: LogicalDeletedInfo?) {
        var superInfo: LogicalDeletedInfo? = null
        for (superType in superTypes) {
            superInfo = superType.logicalDeletedInfo
            if (superInfo != null) {
                break
            }
        }
        if (superInfo != null && declaredLogicalDeletedInfo != null) {
            throw AssertionError(
                "Internal bug, @LogicalDeleted field is configured in both \"" +
                    this +
                    "\" and its super type"
            )
        }
        this.declaredLogicalDeletedInfo0 = declaredLogicalDeletedInfo
        logicalDeletedInfo0 = if (superInfo != null) {
            superInfo.to(getProp(superInfo.prop.name))
        } else {
            declaredLogicalDeletedInfo
        }
    }

    override val logicalDeletedInfo: LogicalDeletedInfo?
        get() = logicalDeletedInfo0

    override val keyMatcher: KeyMatcher
        get() = keyMatcher0

    override val mappedIds: List<MappedId>
        get() {
            val cached = mappedIds0
            if (cached != null) {
                return cached
            }
            val resolved = MappedId.resolve(this)
            mappedIds0 = resolved
            return resolved
        }

    override val fakeUpdateProp: ImmutableProp?
        get() = fakeUpdateProp0

    private fun resolveFakeUpdateProp() {
        val keyProps = HashSet<ImmutableProp>(keyMatcher.allProps)
        var bestProp: ImmutableProp? = null
        var bestPriority = Int.MAX_VALUE
        for (prop in props.values) {
            if (!isFakeUpdateCandidate(prop)) {
                continue
            }
            val priority = fakeUpdatePriority(prop, keyProps)
            if (priority < bestPriority) {
                bestProp = prop
                bestPriority = priority
            }
        }
        fakeUpdateProp0 = bestProp ?: idProp0
    }

    private fun isFakeUpdateCandidate(prop: ImmutableProp): Boolean {
        // This runs before Metadata.register(type), so do not resolve storage,
        // dependencies, embedded type or association target type here.
        val category = prop.category
        if (category.isList ||
            prop.isTransient ||
            prop.isFormula ||
            prop.sqlTemplate != null ||
            isViewProp(prop)
        ) {
            return false
        }
        if (category == ImmutablePropCategory.REFERENCE) {
            val associationAnnotation = prop.associationAnnotation
            if (associationAnnotation is OneToOne &&
                associationAnnotation.mappedBy.isNotEmpty()
            ) {
                return false
            }
            if (associationAnnotation !is ManyToOne &&
                associationAnnotation !is OneToOne
            ) {
                return false
            }
            if (prop.getAnnotation(JoinTable::class.java) != null) {
                return false
            }
        } else if (category != ImmutablePropCategory.SCALAR) {
            return false
        }
        val inheritanceInfo = this.inheritanceInfo
        return inheritanceInfo == null || inheritanceInfo.strategy != InheritanceType.JOINED ||
            inheritanceInfo.isPropAvailableInTable(prop, this)
    }

    override fun isMappedIdProp(prop: ImmutableProp): Boolean {
        var mappedIdProps = mappedIdProps0
        if (mappedIdProps == null) {
            val mappedIds = this.mappedIds
            mappedIdProps = if (mappedIds.isEmpty()) {
                Collections.emptySet()
            } else {
                val set = HashSet<ImmutableProp>(mappedIds.size)
                for (mappedId in mappedIds) {
                    set.add(mappedId.prop)
                }
                Collections.unmodifiableSet(set)
            }
            mappedIdProps0 = mappedIdProps
        }
        return mappedIdProps!!.contains(prop)
    }

    override val props: Map<String, ImmutableProp>
        get() = props0

    private fun createPropMap(redirectedMap: Map<String, PropId>): Map<String, ImmutableProp> {
        val propMap = LinkedHashMap<String, ImmutableProp>()
        for (superType in superTypes) {
            for (prop in superType.props.values) {
                if (!propMap.containsKey(prop.name)) {
                    propMap.putIfAbsent(
                        prop.name,
                        ImmutablePropImpl(
                            prop as ImmutablePropImpl,
                            this,
                            redirectedMap[prop.name]
                        )
                    )
                }
            }
        }
        for (declaredProp in declaredProps0.values) {
            val conflictProp = propMap.put(declaredProp.name, declaredProp)
            if (conflictProp != null && conflictProp !== (declaredProp as ImmutablePropImpl).getOriginal()) {
                throw ModelException(
                    "The property \"" +
                        declaredProp +
                        "\" overrides property of super type, this is not allowed"
                )
            }
        }
        return propMap
    }

    override fun getProp(name: String): ImmutableProp {
        val prop = props[name]
        if (prop == null) {
            throw IllegalArgumentException(
                "There is no property \"" + name + "\" in \"" + this + "\""
            )
        }
        return prop
    }

    override fun getProp(id: PropId): ImmutableProp {
        val index = id.asIndex()
        if (index == -1) {
            return getProp(id.asName()!!)
        }
        val arr = getPropArr()
        if (index < 0 || index >= arr.size) {
            throw IllegalArgumentException(
                "There is no property whose id is " + id + " in \"" + this + "\""
            )
        }
        return arr[index]
    }

    private fun getPropArr(): Array<ImmutableProp> {
        val cached = propArr0
        if (cached != null) {
            return cached
        }
        val arr = if (isMappedSuperclass) {
            props.values.toTypedArray()
        } else {
            val newArr = arrayOfNulls<ImmutableProp>(props.size + 1)
            for (prop in props.values) {
                val index = prop.id.asIndex()
                if (index != -1) {
                    newArr[index] = prop
                }
            }
            @Suppress("UNCHECKED_CAST")
            newArr as Array<ImmutableProp>
        }
        propArr0 = arr
        return arr
    }

    override val embeddedPaths: Map<String, List<ImmutableProp>>
        get() {
            val cached = embeddedPaths0
            if (cached != null) {
                return cached
            }
            val paths = LinkedHashMap<String, List<ImmutableProp>>()
            collectEmbeddedPaths(ArrayList(), paths)
            embeddedPaths0 = paths
            return paths
        }

    private fun collectEmbeddedPaths(
        stack: ArrayList<ImmutableProp>,
        pathMap: MutableMap<String, List<ImmutableProp>>
    ) {
        if (!isEmbeddable) {
            return
        }
        for (prop in props.values) {
            if (prop.isFormula) {
                continue
            }
            stack.add(prop)
            try {
                val targetType = prop.targetType
                if (targetType != null) {
                    (targetType as ImmutableTypeImpl).collectEmbeddedPaths(stack, pathMap)
                } else {
                    pathMap[stack.joinToString(".") { it.name }] =
                        Collections.unmodifiableList(ArrayList(stack))
                }
            } finally {
                stack.removeAt(stack.size - 1)
            }
        }
    }

    override val entityProps: Map<String, ImmutableProp>
        get() {
            val cached = entityProps0
            if (cached != null) {
                return cached
            }
            val map = if (isEntity) {
                if (primarySuperType != null && primarySuperType!!.isEntity) {
                    declaredProps0
                } else {
                    props
                }
            } else {
                Collections.emptyMap()
            }
            entityProps0 = map
            return map
        }

    override val selectableProps: Map<String, ImmutableProp>
        get() {
            val cached = selectableProps0
            if (cached != null) {
                return cached
            }
            val map = LinkedHashMap<String, ImmutableProp>()
            val idProp = idProp0
            if (idProp != null) {
                map[idProp.name] = idProp
            }
            for (prop in props.values) {
                if (!prop.isId && prop.isColumnDefinition) {
                    map[prop.name] = prop
                }
            }
            val result = Collections.unmodifiableMap(map)
            selectableProps0 = result
            return result
        }

    override val selectableScalarProps: Map<String, ImmutableProp>
        get() {
            val cached = selectableScalarProps0
            if (cached != null) {
                return cached
            }
            val map = LinkedHashMap<String, ImmutableProp>()
            for (prop in selectableProps.values) {
                if (!prop.isAssociation(TargetLevel.ENTITY) &&
                    !prop.isLogicalDeleted &&
                    !prop.isExcludedFromAllScalars
                ) {
                    map[prop.name] = prop
                }
            }
            val result = Collections.unmodifiableMap(map)
            selectableScalarProps0 = result
            return result
        }

    override val selectableReferenceProps: Map<String, ImmutableProp>
        get() {
            val cached = selectableReferenceProps0
            if (cached != null) {
                return cached
            }
            val map = LinkedHashMap<String, ImmutableProp>()
            for (prop in props.values) {
                if (prop.isReference(TargetLevel.PERSISTENT) && prop.isColumnDefinition) {
                    map[prop.name] = prop
                }
            }
            val result = Collections.unmodifiableMap(map)
            selectableReferenceProps0 = result
            return result
        }

    override val referenceProps: Map<String, ImmutableProp>
        get() {
            val cached = referenceProps0
            if (cached != null) {
                return cached
            }
            val map = LinkedHashMap<String, ImmutableProp>()
            for (prop in props.values) {
                if (prop.isReference(TargetLevel.PERSISTENT)) {
                    map[prop.name] = prop
                }
            }
            val result = Collections.unmodifiableMap(map)
            referenceProps0 = result
            return result
        }

    override val objectCacheProps: Map<String, ImmutableProp>
        get() {
            val cached = objectCacheProps0
            if (cached != null) {
                return cached
            }
            var map: MutableMap<String, ImmutableProp>? = null
            for (prop in props.values) {
                if (prop.isFormula && prop.sqlTemplate != null) {
                    val targetMap = map ?: LinkedHashMap<String, ImmutableProp>(selectableProps).also { map = it }
                    targetMap[prop.name] = prop
                }
            }
            val builtMap = map
            val result: Map<String, ImmutableProp> = if (builtMap == null) {
                selectableProps
            } else {
                Collections.unmodifiableMap(builtMap)
            }
            objectCacheProps0 = result
            return result
        }

    fun setProps(declaredPropMap: Map<String, ImmutableProp>, redefinedMap: Map<String, PropId>) {
        declaredProps0 = Collections.unmodifiableMap(declaredPropMap)
        props0 = Collections.unmodifiableMap(createPropMap(redefinedMap))
        var propCacheSlot = 0
        var associationOrdinal = 0
        for (prop in props0.values) {
            val propImpl = prop as ImmutablePropImpl
            propImpl.setPropCacheSlot(propCacheSlot++)
            if (prop.category.isAssociation) {
                propImpl.setAssociationOrdinal(associationOrdinal++)
            }
        }
        typeCacheSlotCount0 = associationOrdinal + 1
        propCacheSlotCount0 = propCacheSlot + associationOrdinal * 2
    }

    fun resolveInheritanceInfo() {
        val root = inheritanceRoot
        if (root == null) {
            if (isMappedSuperclass) {
                return
            }
            if (props.values.any { it.isDiscriminator }) {
                throw ModelException(
                    "Illegal type \"" +
                        javaClass.name +
                        "\", property decorated by @" +
                        Discriminator::class.java.name +
                        " can only be used by inheritance root type or its derived types"
                )
            }
            return
        }
        if (root !== this) {
            val rootDiscriminatorProp = root.inheritanceInfo!!.discriminatorProp.toOriginal()
            for (prop in props.values) {
                if (prop.isDiscriminator && prop.toOriginal() !== rootDiscriminatorProp) {
                    throw ModelException(
                        "Illegal type \"" +
                            javaClass.name +
                            "\", @" +
                            Discriminator::class.java.name +
                            " cannot be declared or inherited by inheritance derived type except from inheritance root type"
                    )
                }
            }
            return
        }
        var discriminatorProp: ImmutableProp? = null
        for (prop in props.values) {
            if (prop.isDiscriminator) {
                if (discriminatorProp != null) {
                    throw ModelException(
                        "Illegal type \"" +
                            javaClass.name +
                            "\", multiple discriminator properties are declared: \"" +
                            discriminatorProp +
                            "\" and \"" +
                            prop +
                            "\""
                    )
                }
                discriminatorProp = prop
            }
        }
        if (discriminatorProp == null) {
            throw ModelException(
                "Illegal type \"" +
                    javaClass.name +
                    "\", inheritance root type must declare or inherit a scalar property decorated by @" +
                    Discriminator::class.java.name
            )
        }
        declaredInheritanceInfo = InheritanceInfo(
            this,
            declaredInheritance!!.strategy,
            declaredInheritance.joinedTableDissociateAction,
            discriminatorProp
        )
    }

    fun setKeyGroups(keyGroups: Map<String, Set<ImmutableProp>>) {
        keyMatcher0 = if (keyGroups.isEmpty()) {
            KeyMatcher.EMPTY
        } else {
            KeyMatcher.of(this, keyGroups)
        }
    }

    override fun getTableName(strategy: MetadataStrategy): String =
        tableNameCache.get(strategy)

    private fun getTableName0(strategy: MetadataStrategy): String {
        val inheritanceInfo = this.inheritanceInfo
        val root = inheritanceRoot
        if (inheritanceInfo != null &&
            inheritanceInfo.strategy == InheritanceType.SINGLE_TABLE &&
            root != null &&
            root !== this
        ) {
            return root.getTableName(strategy)
        }
        val table = javaClass.getAnnotation(Table::class.java)
        val schema0 = table?.schema ?: ""
        val schema: String? = if (schema0.isEmpty()) {
            strategy.schemaStrategy.tableSchema(this)
        } else {
            strategy.metaStringResolver.resolve(schema0)
        }
        val tableName0 = table?.name ?: ""
        val tableName = if (tableName0.isEmpty()) {
            strategy.namingStrategy.tableName(this)
        } else {
            Utils.resolveMetaString(tableName0, strategy.metaStringResolver)
        }
        return if (schema.isNullOrEmpty()) tableName else "$schema.$tableName"
    }

    override fun toString(): String = javaClass.name

    private fun validateEntity() {
        if (!isEntity) {
            throw IllegalStateException(
                "The current type \"" +
                    this +
                    "\" is not entity"
            )
        }
    }

    private fun validateEmbeddedIdType(type: ImmutableType, path: String?) {
        val prefix = if (path != null) "$path." else ""
        for (prop in type.props.values) {
            if (prop.isNullable) {
                throw ModelException(
                    "Illegal id property \"" +
                        this +
                        "\", the embedded property \"" +
                        prefix + prop.name +
                        "\" cannot be nullable"
                )
            }
            if (prop.isEmbedded(EmbeddedLevel.SCALAR)) {
                validateEmbeddedIdType(prop.targetType!!, prefix + prop.name)
            }
        }
    }

    class BuilderImpl : ImmutableType.Builder {

        private val kotlinType: KClass<*>?

        private val javaClass: Class<*>

        private val superTypes: Set<ImmutableType>

        private val draftFactory: BiFunction<DraftContext, Any?, Draft>?

        private val keyPropNames = ArrayList<String>()

        private val propBuilderMap = LinkedHashMap<String, PropBuilder>()

        private val propIds = LinkedHashSet<PropId>()

        private val redefinedMap = HashMap<String, PropId>()

        private var idPropName: String? = null

        private var versionPropName: String? = null

        private var logicalDeletedPropName: String? = null

        constructor(
            javaClass: Class<*>,
            superTypes: Collection<ImmutableType>,
            draftFactory: BiFunction<DraftContext, Any?, Draft>?
        ) {
            if (View::class.java.isAssignableFrom(javaClass)) {
                throw ModelException(
                    "Illegal type \"" +
                        javaClass.name +
                        "\", immutable type can not inherit \"" +
                        View::class.java.name +
                        "\""
                )
            }
            this.kotlinType = null
            this.javaClass = javaClass
            this.superTypes = standardSuperTypes(superTypes)
            this.draftFactory = draftFactory
            for (superType in superTypes) {
                for (prop in superType.props.values) {
                    val id = prop.id
                    if (id.asIndex() != -1) {
                        propIds.add(id)
                    }
                }
            }
        }

        constructor(
            kotlinType: KClass<*>,
            superTypes: Collection<ImmutableType>,
            draftFactory: BiFunction<DraftContext, Any?, Draft>?
        ) {
            val javaClass0 = (kotlinType as ClassBasedDeclarationContainer).jClass
            if (View::class.java.isAssignableFrom(javaClass0)) {
                throw ModelException(
                    "Illegal type \"" +
                        javaClass0.name +
                        "\", immutable type can not inherit \"" +
                        View::class.java.name +
                        "\""
                )
            }
            this.kotlinType = kotlinType
            this.javaClass = javaClass0
            this.superTypes = standardSuperTypes(superTypes)
            this.draftFactory = draftFactory
            for (superType in superTypes) {
                for (prop in superType.props.values) {
                    val id = prop.id
                    if (id.asIndex() != -1) {
                        propIds.add(id)
                    }
                }
            }
        }

        private fun standardSuperTypes(superTypes: Collection<ImmutableType>): Set<ImmutableType> {
            if (superTypes.isEmpty()) {
                return Collections.emptySet()
            }
            if (javaClass.isAnnotationPresent(Embeddable::class.java)) {
                throw ModelException(
                    "Illegal type \"" +
                        javaClass.name +
                        "\", embeddable type does not support inheritance"
                )
            }
            val set = LinkedHashSet(superTypes)
            if (javaClass.isAnnotationPresent(Immutable::class.java)) {
                if (set.size > 1) {
                    throw ModelException(
                        "Illegal type \"" +
                            javaClass.name +
                            "\", simple immutable type does not support multiple inheritance"
                    )
                }
                if (!set.iterator().next().javaClass.isAnnotationPresent(Immutable::class.java)) {
                    throw ModelException(
                        "Illegal type \"" +
                            javaClass.name +
                            "\", simple immutable type can only inherit simple immutable type"
                    )
                }
            } else {
                for (superType in set) {
                    if (superType.isEntity) {
                        if (!javaClass.isAnnotationPresent(Entity::class.java)) {
                            throw ModelException(
                                "Illegal type \"" +
                                    javaClass.name +
                                    "\", mapped super class cannot inherit entity type"
                            )
                        }
                    } else if (!superType.isMappedSuperclass) {
                        throw ModelException(
                            "Illegal type \"" +
                                javaClass.name +
                                "\", the super type \"" +
                                superType +
                                "\"" +
                                (
                                    if (javaClass.isAnnotationPresent(Entity::class.java)) {
                                        " is neither entity nor mapped super class"
                                    } else {
                                        " is not mapped super class"
                                    }
                                    )
                        )
                    }
                }
            }
            if (set.size > 1) {
                val superPropMap = HashMap<String, ImmutableProp>()
                for (superType in superTypes) {
                    for (prop in superType.props.values) {
                        val oldProp = superPropMap.put(prop.name, prop)
                        if (oldProp != null) {
                            if (oldProp.category !== prop.category) {
                                throw ModelException(
                                    "Illegal type \"" +
                                        javaClass.name +
                                        "\", conflict super properties: \"" +
                                        oldProp +
                                        "\" and \"" +
                                        prop +
                                        "\", this first one is " +
                                        oldProp.category +
                                        " and the second is " +
                                        prop.category
                                )
                            }
                            if (oldProp.genericType != prop.genericType) {
                                throw ModelException(
                                    "Illegal type \"" +
                                        javaClass.name +
                                        "\", conflict super properties: \"" +
                                        oldProp +
                                        "\" and \"" +
                                        prop +
                                        "\", their types are different"
                                )
                            }
                            if (oldProp.isNullable != prop.isNullable) {
                                throw ModelException(
                                    "Illegal type \"" +
                                        javaClass.name +
                                        "\", conflict super properties: \"" +
                                        oldProp +
                                        "\" and \"" +
                                        prop +
                                        "\", their nullity are different"
                                )
                            }
                            if (oldProp.isInputNotNull != prop.isInputNotNull) {
                                throw ModelException(
                                    "Illegal type \"" +
                                        javaClass.name +
                                        "\", conflict super properties: \"" +
                                        oldProp +
                                        "\" and \"" +
                                        prop +
                                        "\", their input nullity are different"
                                )
                            }
                            if ((oldProp as ImmutablePropImpl).getMappedByValue() != (prop as ImmutablePropImpl).getMappedByValue()) {
                                throw ModelException(
                                    "Illegal type \"" +
                                        javaClass.name +
                                        "\", conflict super properties: \"" +
                                        oldProp +
                                        "\" and \"" +
                                        prop +
                                        "\", their configuration `mappedBy` are different"
                                )
                            }
                            if (oldProp.primaryAnnotationType !== prop.primaryAnnotationType) {
                                throw ModelException(
                                    "Illegal type \"" +
                                        javaClass.name +
                                        "\", conflict super properties: \"" +
                                        oldProp +
                                        "\" and \"" +
                                        prop +
                                        "\", the first one is decorated by \"@" +
                                        oldProp.primaryAnnotationType.name +
                                        "\" but the second one is decorated by \"@" +
                                        prop.primaryAnnotationType.name +
                                        "\""
                                )
                            }
                        }
                    }
                }
            }
            return Collections.unmodifiableSet(set)
        }

        override fun redefine(name: String, id: Int): ImmutableType.Builder {
            var found: ImmutableProp? = null
            for (superType in superTypes) {
                found = superType.props[name]
                if (found != null) {
                    break
                }
            }
            val superProp = found ?: throw IllegalArgumentException(
                "Cannot redefine \"" +
                    name +
                    "\" because there is no such property in super types"
            )
            if (superProp.id.asIndex() != -1) {
                throw IllegalArgumentException(
                    "Cannot redefine the property \"" +
                        name +
                        "\" because it is already based on integer id"
                )
            }
            redefinedMap[name] = PropId.byIndex(id)
            return this
        }

        override fun id(id: Int, name: String, elementType: Class<*>): ImmutableType.Builder {
            if (!javaClass.isAnnotationPresent(Entity::class.java) &&
                !javaClass.isAnnotationPresent(MappedSuperclass::class.java)
            ) {
                throw IllegalStateException(
                    "Cannot set id property for type \"" +
                        javaClass.name +
                        "\" which is not entity or mapped super class"
                )
            }
            for (superType in superTypes) {
                val superIdProp = superType.idProp
                if (superIdProp != null) {
                    throw IllegalStateException(
                        "Cannot set id property for type \"" +
                            javaClass.name +
                            "\" because there is an id property in the super type \"" +
                            superType.javaClass.name +
                            "\""
                    )
                }
            }
            if (idPropName != null) {
                throw IllegalStateException(
                    "Conflict id properties \"" +
                        idPropName +
                        "\" and \"" +
                        name +
                        "\" in \"" +
                        javaClass.name +
                        "\""
                )
            }
            idPropName = name
            return add(
                id,
                name,
                category(elementType),
                elementType,
                false
            )
        }

        override fun key(
            id: Int,
            name: String,
            elementType: Class<*>,
            nullable: Boolean
        ): ImmutableType.Builder {
            if (!javaClass.isAnnotationPresent(Entity::class.java) &&
                !javaClass.isAnnotationPresent(MappedSuperclass::class.java)
            ) {
                throw IllegalStateException(
                    "Cannot set key property for type \"" +
                        javaClass.name +
                        "\" which is not entity or mapped super class"
                )
            }
            keyPropNames.add(name)
            return add(id, name, category(elementType), elementType, nullable)
        }

        override fun keyReference(
            id: Int,
            name: String,
            associationAnnotationType: Class<out Annotation>,
            elementType: Class<*>,
            nullable: Boolean
        ): ImmutableType.Builder {
            if (associationAnnotationType !== OneToOne::class.java &&
                associationAnnotationType !== ManyToOne::class.java
            ) {
                throw IllegalArgumentException(
                    "The `associationAnnotationType` must be `OneOne` or `ManyToOne`"
                )
            }
            keyPropNames.add(name)
            return add(
                id,
                name,
                ImmutablePropCategory.REFERENCE,
                elementType,
                nullable,
                associationAnnotationType
            )
        }

        override fun version(id: Int, name: String): ImmutableType.Builder {
            if (!javaClass.isAnnotationPresent(Entity::class.java) &&
                !javaClass.isAnnotationPresent(MappedSuperclass::class.java)
            ) {
                throw IllegalStateException(
                    "Cannot set version property for type \"" +
                        javaClass.name +
                        "\" which is not entity or mapped super class"
                )
            }
            for (superType in superTypes) {
                if (superType.versionProp != null) {
                    throw IllegalStateException(
                        "Cannot set version property for type \"" +
                            javaClass.name +
                            "\" because there is an version property in the super type \"" +
                            superType.javaClass.name +
                            "\""
                    )
                }
            }
            if (versionPropName != null) {
                throw IllegalStateException(
                    "Conflict version properties \"" +
                        versionPropName +
                        "\" and \"" +
                        name +
                        "\" in \"" +
                        javaClass.name +
                        "\""
                )
            }
            versionPropName = name
            return add(id, name, ImmutablePropCategory.SCALAR, Int::class.javaPrimitiveType!!, false)
        }

        override fun logicalDeleted(
            id: Int,
            name: String,
            elementType: Class<*>,
            nullable: Boolean
        ): ImmutableType.Builder {
            if (!javaClass.isAnnotationPresent(Entity::class.java) &&
                !javaClass.isAnnotationPresent(MappedSuperclass::class.java)
            ) {
                throw IllegalStateException(
                    "Cannot set logical deleted property for type \"" +
                        javaClass.name +
                        "\" which is not entity or mapped super class"
                )
            }
            validateNotInheritanceDerivedType("@LogicalDeleted")
            for (superType in superTypes) {
                if (superType.logicalDeletedInfo != null) {
                    throw IllegalStateException(
                        "Cannot set logical deleted property for type \"" +
                            javaClass.name +
                            "\" because there is an id property in the super type \"" +
                            superType.javaClass.name +
                            "\""
                    )
                }
            }
            if (logicalDeletedPropName != null) {
                throw IllegalStateException(
                    "Conflict logical deleted properties \"" +
                        logicalDeletedPropName +
                        "\" and \"" +
                        name +
                        "\" in \"" +
                        javaClass.name +
                        "\""
                )
            }
            logicalDeletedPropName = name
            return add(id, name, ImmutablePropCategory.SCALAR, elementType, nullable)
        }

        private fun validateNotInheritanceDerivedType(annotation: String) {
            if (!javaClass.isAnnotationPresent(Entity::class.java)) {
                return
            }
            for (superType in superTypes) {
                if (superType.isEntity && superType.inheritanceRoot != null) {
                    throw ModelException(
                        "Illegal type \"" +
                            javaClass.name +
                            "\", " +
                            annotation +
                            " can only be declared by inheritance root type or mapped super class"
                    )
                }
            }
        }

        override fun add(
            id: Int,
            name: String,
            category: ImmutablePropCategory,
            elementType: Class<*>,
            nullable: Boolean
        ): ImmutableType.Builder = add(
            id,
            name,
            category,
            elementType,
            nullable,
            null
        )

        override fun add(
            id: Int,
            name: String,
            associationType: Class<out Annotation>,
            elementType: Class<*>,
            nullable: Boolean
        ): ImmutableType.Builder {
            val category = when (associationType) {
                OneToOne::class.java, ManyToOne::class.java -> ImmutablePropCategory.REFERENCE
                OneToMany::class.java, ManyToMany::class.java, ManyToManyView::class.java ->
                    ImmutablePropCategory.REFERENCE_LIST
                else -> throw IllegalArgumentException("Invalid association type")
            }
            return add(
                id,
                name,
                category,
                elementType,
                nullable,
                associationType
            )
        }

        private fun add(
            id: Int,
            name: String,
            category: ImmutablePropCategory,
            elementType: Class<*>,
            nullable: Boolean,
            associationType: Class<out Annotation>?
        ): ImmutableType.Builder {
            if (category.isAssociation &&
                elementType.isAnnotationPresent(Entity::class.java) &&
                !javaClass.isAnnotationPresent(Entity::class.java) &&
                !javaClass.isAnnotationPresent(MappedSuperclass::class.java)
            ) {
                throw IllegalStateException("Cannot set association for type that is not entity or mapped super class")
            }
            val propId: PropId
            if (id == -1) {
                propId = PropId.byName(name)
            } else {
                if (javaClass.isAnnotationPresent(MappedSuperclass::class.java)) {
                    throw IllegalArgumentException("The prop-id of properties in mapped super class must be -1")
                }
                propId = PropId.byIndex(id)
                if (!propIds.add(propId)) {
                    throw IllegalArgumentException(
                        "The property id \"" +
                            id +
                            "." +
                            name +
                            "\" is already exists in current type or the super type"
                    )
                }
            }
            if (propBuilderMap.containsKey(name)) {
                throw IllegalArgumentException(
                    "The property \"" +
                        javaClass.name +
                        "." +
                        name +
                        "\", it is already exists"
                )
            }
            for (superType in superTypes) {
                val superProp = superType.props[name]
                if (superProp != null && superProp.id.asIndex() != -1) {
                    throw IllegalArgumentException(
                        "The property \"" +
                            javaClass.name +
                            "." +
                            name +
                            "\" is already exists in super type \"" +
                            superType +
                            "\""
                    )
                }
            }
            propBuilderMap[name] = PropBuilder(
                propId,
                name,
                category,
                elementType,
                nullable,
                associationType
            )
            return this
        }

        override fun build(): ImmutableType {
            val kt = kotlinType
            val type = if (kt != null) {
                ImmutableTypeImpl(kt, superTypes, draftFactory)
            } else {
                ImmutableTypeImpl(javaClass, superTypes, draftFactory)
            }

            val map = LinkedHashMap<String, ImmutableProp>()
            for ((key, propBuilder) in propBuilderMap) {
                map[key] = propBuilder.build(type)
            }
            type.setProps(map, redefinedMap)
            type.resolveInheritanceInfo()

            val idName = idPropName
            if (idName != null) {
                type.setIdProp(type.declaredProps[idName]!!)
            } else {
                for (superType in type.superTypes) {
                    val superIdProp = superType.idProp
                    if (superIdProp != null) {
                        type.setIdProp(superIdProp)
                        break
                    }
                }
            }

            val versionName = versionPropName
            if (versionName != null) {
                type.setVersionProp(type.declaredProps[versionName])
            } else {
                for (superType in type.superTypes) {
                    val superVersionProp = superType.versionProp
                    if (superVersionProp != null) {
                        type.setVersionProp(superVersionProp)
                        break
                    }
                }
            }

            type.validateVersionInheritance()

            val deletedName = logicalDeletedPropName
            if (deletedName != null) {
                type.setDeclaredLogicalDeletedInfo(LogicalDeletedInfo.of(type.declaredProps[deletedName]!!))
            } else {
                type.setDeclaredLogicalDeletedInfo(null)
            }

            val keyGroupMap = LinkedHashMap<String, MutableSet<ImmutableProp>>()
            for (superType in superTypes) {
                for ((group, keyProps) in superType.keyMatcher.toMap()) {
                    keyGroupMap
                        .getOrPut(group) { LinkedHashSet<ImmutableProp>() }
                        .addAll(keyProps)
                }
            }
            for (keyPropName in keyPropNames) {
                val prop = type.declaredProps[keyPropName]!!
                val keys = prop.getAnnotation(Keys::class.java)
                if (keys != null) {
                    for (key in keys.value) {
                        val group = key.group
                        keyGroupMap
                            .getOrPut(group) { LinkedHashSet<ImmutableProp>() }
                            .add(prop)
                    }
                } else {
                    val key = prop.getAnnotation(Key::class.java)
                    if (key != null) {
                        val group = key.group
                        keyGroupMap
                            .getOrPut(group) { LinkedHashSet<ImmutableProp>() }
                            .add(prop)
                    }
                }
            }
            type.setKeyGroups(keyGroupMap)
            type.resolveFakeUpdateProp()
            Metadata.register(type)
            return type
        }

        private companion object {

            private fun category(elementType: Class<*>): ImmutablePropCategory =
                if (elementType.isAnnotationPresent(Embeddable::class.java)) {
                    ImmutablePropCategory.REFERENCE
                } else {
                    ImmutablePropCategory.SCALAR
                }
        }
    }

    private class PropBuilder(
        val id: PropId,
        val name: String,
        val category: ImmutablePropCategory,
        val elementType: Class<*>,
        val nullable: Boolean,
        val associationType: Class<out Annotation>?
    ) {

        fun build(declaringType: ImmutableTypeImpl): ImmutableProp =
            ImmutablePropImpl(
                declaringType,
                id,
                name,
                category,
                elementType,
                nullable,
                associationType
            )
    }

    private companion object {

        private val SQL_ANNOTATION_TYPES: Array<Class<out Annotation>> = arrayOf(
            Entity::class.java,
            MappedSuperclass::class.java,
            Embeddable::class.java
        )

        private fun determineInstantiable(javaClass: Class<*>, inheritanceRoot: ImmutableType?): Boolean {
            val instantiability = javaClass.getAnnotation(Entity::class.java).instantiability
            return when (instantiability) {
                EntityInstantiability.AUTO ->
                    inheritanceRoot == null || inheritanceRoot.javaClass != javaClass
                EntityInstantiability.ABSTRACT -> {
                    if (inheritanceRoot == null) {
                        throw ModelException(
                            "Illegal type \"" +
                                javaClass.name +
                                "\", @" +
                                Entity::class.java.name +
                                "(instantiability = " +
                                EntityInstantiability.ABSTRACT +
                                ") can only be used by inheritance entity types"
                        )
                    }
                    false
                }
                EntityInstantiability.INSTANTIABLE -> true
                else -> throw AssertionError(
                    "Internal bug: unexpected instantiability \"" + instantiability + "\""
                )
            }
        }

        private fun isViewProp(prop: ImmutableProp): Boolean {
            val primaryAnnotationType = prop.primaryAnnotationType
            return primaryAnnotationType == IdView::class.java ||
                primaryAnnotationType == ManyToManyView::class.java
        }

        private fun fakeUpdatePriority(prop: ImmutableProp, keyProps: Set<ImmutableProp>): Int {
            if (prop.isVersion) {
                return 10
            }
            if (prop.isDiscriminator) {
                return 20
            }
            if (prop.isId) {
                return 80
            }
            if (prop.category == ImmutablePropCategory.REFERENCE) {
                return 40
            }
            if (prop.elementClass.getAnnotation(Embeddable::class.java) != null) {
                return 50
            }
            if (prop.isLogicalDeleted) {
                return 60
            }
            if (isKeyProp(prop, keyProps)) {
                return 70
            }
            return 30
        }

        private fun isKeyProp(prop: ImmutableProp, keyProps: Set<ImmutableProp>): Boolean {
            val original = prop.toOriginal()
            for (keyProp in keyProps) {
                if (keyProp.toOriginal() === original) {
                    return true
                }
            }
            return false
        }
    }
}

@Suppress("UNCHECKED_CAST")
private fun <T> unsafeCast(value: Any?): T = value as T
