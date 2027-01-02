package org.babyfish.jimmer.meta

import org.babyfish.jimmer.json.converter.Converter
import org.babyfish.jimmer.sql.DissociateAction
import org.babyfish.jimmer.runtime.DraftContext
import org.babyfish.jimmer.runtime.DraftSpi
import kotlin.reflect.KClass

actual interface ImmutableType {
    val microServiceName: String? get() = null
    val version: String
    val kotlinClass: KClass<*>
    actual val superTypes: Set<ImmutableType>
    val draftFactory: ((DraftContext?, Any?) -> DraftSpi)?
    actual val props: Map<String, ImmutableProp>
    actual val idProp: ImmutableProp
    actual val versionProp: ImmutableProp?
    actual val declaredProps: Map<String, ImmutableProp>
    actual val allTypes: Set<ImmutableType>
    actual val directDerivedTypes: Set<ImmutableType>
    actual val allDerivedTypes: Set<ImmutableType>
    actual val isEntity: Boolean
    actual val isInstantiable: Boolean
    actual val isMappedSuperclass: Boolean
    actual val isEmbeddable: Boolean
    actual val immutableAnnotation: Annotation?
    val primarySuperType: ImmutableType?
        get() = superTypes.firstOrNull { !it.isMappedSuperclass }
    val inheritanceRoot: ImmutableType?
        get() = null
    val inheritanceInfo: InheritanceInfo?
        get() = null
    val discriminatorValue: String?
        get() = null
    val logicalDeletedProp: ImmutableProp?
        get() = null
    val keyProps: List<ImmutableProp>
        get() = emptyList()
    val tableName: String? get() = null
    fun hasDerivedTypes(): Boolean = directDerivedTypes.isNotEmpty()
    fun isAssignableFrom(type: ImmutableType): Boolean =
        type === this || type.allTypes.contains(this)
    fun getProp(name: String): ImmutableProp =
        props[name] ?: throw IllegalArgumentException("No property '$name' in $kotlinClass")
    fun getProp(id: PropId): ImmutableProp {
        val index = id.asIndex()
        return if (index >= 0) {
            props.values.firstOrNull { it.id.asIndex() == index }
                ?: throw IllegalArgumentException("No property index '$index' in $kotlinClass")
        } else {
            getProp(id.asName())
        }
    }

    companion object {
        private val registry = mutableMapOf<KClass<*>, ImmutableType>()
        private val propReferences = mutableMapOf<kotlin.reflect.KProperty1<*, *>, ImmutableProp>()

        fun get(type: KClass<*>): ImmutableType =
            registry[type] ?: throw IllegalStateException("The type $type is not registered as immutable type")

        fun tryGet(type: KClass<*>): ImmutableType? = registry[type]

        fun registeredTypes(): List<ImmutableType> = registry.values.toList()

        fun registerPropReference(reference: kotlin.reflect.KProperty1<*, *>, prop: ImmutableProp) {
            propReferences[reference] = prop
        }

        fun tryGetPropReference(reference: kotlin.reflect.KProperty1<*, *>): ImmutableProp? =
            propReferences[reference]

        internal fun tryGetPropByName(name: String): ImmutableProp? {
            // Native KProperty1 does not expose its declaring class. Generated metadata
            // registers exact property references; this fallback supports hand-built metadata.
            for (type in registry.values) {
                val prop = type.props[name] ?: continue
                return prop
            }
            return null
        }

        fun newBuilder(
            version: String,
            type: KClass<*>,
            superTypes: List<ImmutableType> = emptyList(),
            factory: ((DraftContext?, Any?) -> DraftSpi)? = null
        ): Builder = Builder(version, type, superTypes, factory)

        internal fun register(type: ImmutableType) {
            registry[type.kotlinClass] = type
        }
    }

    class Builder internal constructor(
        private val version: String,
        private val type: KClass<*>,
        private val superTypes: List<ImmutableType>,
        private val factory: ((DraftContext?, Any?) -> DraftSpi)?
    ) {
        private val props = mutableListOf<Triple<Int, String, NativePropBuilder>>()
        private val idIndexes = mutableSetOf<Int>()
        private val converters = mutableMapOf<Int, Converter<*, *>>()
        private val columnNames = mutableMapOf<Int, String>()
        private val enumValues = mutableMapOf<Int, List<Enum<*>>>()
        private val enumNames = mutableMapOf<Int, List<String>>()
        private val versionIndexes = mutableSetOf<Int>()
        private val logicalDeletedIndexes = mutableSetOf<Int>()
        private val keyIndexes = mutableSetOf<Int>()
        private val dissociateActions = mutableMapOf<Int, org.babyfish.jimmer.sql.DissociateAction>()
        private val mappedByNames = mutableMapOf<Int, String>()
        private val middleTables = mutableMapOf<Int, String>()
        private val joinColumns = mutableMapOf<Int, String>()
        private val inverseJoinColumns = mutableMapOf<Int, String>()
        private val propOverrides = mutableMapOf<Int, MutableMap<String, String>>()
        private val formulaIndexes = mutableSetOf<Int>()
        private val transientIndexes = mutableSetOf<Int>()
        private val transientResolverIndexes = mutableSetOf<Int>()
        private val serializedIndexes = mutableSetOf<Int>()
        private val transientResolverFactories = mutableMapOf<Int, (Any) -> Any>()
        private val formulaSqls = mutableMapOf<Int, String>()
        private val formulaDependencyPaths = mutableMapOf<Int, List<List<String>>>()
        private val discriminatorIndexes = mutableSetOf<Int>()
        private var tableName: String? = null
        private var microServiceNameValue: String? = null
        private var isEmbeddableValue: Boolean = false
        private var isMappedSuperclassValue: Boolean = false
        private var isInstantiableValue: Boolean = true
        private var inheritanceStrategyValue: org.babyfish.jimmer.sql.InheritanceType? = null
        private var joinedTableDissociateActionValue: org.babyfish.jimmer.sql.JoinedTableDissociateAction =
            org.babyfish.jimmer.sql.JoinedTableDissociateAction.DELETE
        private var discriminatorValueValue: String? = null

        fun table(name: String): Builder {
            tableName = name
            return this
        }

        fun microServiceName(name: String?): Builder {
            microServiceNameValue = name
            return this
        }

        fun converter(index: Int, converter: Converter<*, *>): Builder {
            converters[index] = converter
            return this
        }

        fun column(index: Int, name: String): Builder {
            columnNames[index] = name
            return this
        }

        fun embeddable(): Builder {
            isEmbeddableValue = true
            return this
        }

        fun mappedSuperclass(): Builder {
            isMappedSuperclassValue = true
            return this
        }

        fun instantiable(value: Boolean): Builder {
            isInstantiableValue = value
            return this
        }

        fun inheritance(strategy: org.babyfish.jimmer.sql.InheritanceType): Builder {
            inheritanceStrategyValue = strategy
            return this
        }

        fun discriminatorValue(value: String): Builder {
            discriminatorValueValue = value
            return this
        }

        fun discriminator(index: Int): Builder {
            discriminatorIndexes += index
            return this
        }

        fun propOverride(index: Int, propPath: String, columnName: String): Builder {
            propOverrides.getOrPut(index) { mutableMapOf() }[propPath] = columnName
            return this
        }

        fun formula(
            index: Int,
            sql: String? = null,
            dependencies: List<List<String>> = emptyList()
        ): Builder {
            formulaIndexes += index
            if (sql != null) formulaSqls[index] = sql
            if (dependencies.isNotEmpty()) formulaDependencyPaths[index] = dependencies
            return this
        }

        fun transient(
            index: Int,
            hasResolver: Boolean = false,
            resolverFactory: ((Any) -> Any)? = null
        ): Builder {
            transientIndexes += index
            if (hasResolver) transientResolverIndexes += index
            if (resolverFactory != null) transientResolverFactories[index] = resolverFactory
            return this
        }

        fun serialized(index: Int): Builder {
            serializedIndexes += index
            return this
        }

        fun enumValues(index: Int, values: List<Enum<*>>): Builder {
            enumValues[index] = values
            return this
        }

        fun enumNames(index: Int, names: List<String>): Builder {
            enumNames[index] = names
            return this
        }

        fun mappedBy(index: Int, name: String): Builder {
            mappedByNames[index] = name
            return this
        }

        fun middleTable(index: Int, name: String): Builder {
            middleTables[index] = name
            return this
        }

        fun joinColumn(index: Int, name: String): Builder {
            joinColumns[index] = name
            return this
        }

        fun inverseJoinColumn(index: Int, name: String): Builder {
            inverseJoinColumns[index] = name
            return this
        }

        fun dissociateAction(index: Int, action: org.babyfish.jimmer.sql.DissociateAction): Builder {
            dissociateActions[index] = action
            return this
        }

        fun id(index: Int, name: String, elementType: KClass<*>): Builder {
            idIndexes += index
            return add(index, name, ImmutablePropCategory.SCALAR, elementType, false)
        }

        fun key(index: Int, name: String, elementType: KClass<*>, nullable: Boolean): Builder {
            keyIndexes += index
            return add(index, name, ImmutablePropCategory.SCALAR, elementType, nullable)
        }

        fun add(
            index: Int,
            name: String,
            category: ImmutablePropCategory,
            elementType: KClass<*>,
            nullable: Boolean
        ): Builder {
            props += Triple(index, name, NativePropBuilder(name, category, elementType, nullable, idIndexes.contains(index)))
            return this
        }

        fun add(
            index: Int,
            name: String,
            annotationType: KClass<*>,
            elementType: KClass<*>,
            nullable: Boolean
        ): Builder {
            val category = when (annotationType.simpleName) {
                "OneToMany", "ManyToMany", "ManyToManyView" -> ImmutablePropCategory.REFERENCE_LIST
                else -> ImmutablePropCategory.REFERENCE
            }
            return add(index, name, category, elementType, nullable)
        }

        fun redefine(name: String, index: Int): Builder = this

        fun version(index: Int, name: String): Builder {
            versionIndexes += index
            return add(index, name, ImmutablePropCategory.SCALAR, Int::class, false)
        }

        fun logicalDeleted(index: Int, name: String, elementType: KClass<*>, nullable: Boolean): Builder {
            logicalDeletedIndexes += index
            return add(index, name, ImmutablePropCategory.SCALAR, elementType, nullable)
        }

        fun keyReference(
            index: Int,
            name: String,
            annotationType: KClass<*>,
            targetType: KClass<*>,
            nullable: Boolean
        ): Builder {
            keyIndexes += index
            return add(index, name, ImmutablePropCategory.REFERENCE, targetType, nullable)
        }


        fun build(): ImmutableType {
            val primarySuperType = superTypes.firstOrNull { !it.isMappedSuperclass }
            val isEntityValue = !isEmbeddableValue && !isMappedSuperclassValue
            val root: ImmutableType? = when {
                !isEntityValue -> null
                inheritanceStrategyValue != null -> null // resolved to result after creation
                primarySuperType != null && primarySuperType.isEntity ->
                    primarySuperType.inheritanceRoot ?: primarySuperType
                else -> null
            }
            val result = DefaultImmutableType(
                version,
                type,
                superTypes.toSet(),
                factory,
                isEntityValue = isEntityValue,
                isInstantiableValue = isInstantiableValue,
                isMappedSuperclassValue = isMappedSuperclassValue,
                isEmbaddableValue = isEmbeddableValue,
                tableNameValue = tableName,
                microServiceNameValue = microServiceNameValue
            )
            val emittedNames = props.map { it.second }.toSet()
            val inherited = ArrayList<Pair<ImmutableProp, Triple<Boolean, Boolean, Boolean>>>()
            val addedNames = mutableSetOf<String>()
            for (superType in superTypes) {
                for (superProp in superType.props.values) {
                    if (superProp.name in emittedNames || !addedNames.add(superProp.name)) continue
                    inherited.add(
                        (superProp as NativeImmutableProp).cloneFor(result) to Triple(
                            superType.versionProp === superProp,
                            superType.keyProps.contains(superProp),
                            superProp.isLogicalDeleted
                        )
                    )
                }
            }
            for ((prop, flags) in inherited) {
                result.addProp(
                    prop,
                    prop.isId,
                    flags.first,
                    flags.third,
                    flags.second
                )
            }
            var syntheticIndex = 0
            for ((index, name, builder) in props) {
                val resolvedIndex = if (index >= 0) index else syntheticIndex++
                val prop = NativeImmutableProp(
                    result,
                    PropId.byIndex(resolvedIndex),
                    name,
                    builder.category,
                    builder.elementType,
                    builder.nullable,
                    builder.isId,
                    converters[index],
                    columnNames[index],
                    enumValues[index],
                    enumNames[index],
                    mappedByNames[index],
                    middleTables[index],
                    joinColumns[index],
                    inverseJoinColumns[index],
                    logicalDeletedIndexes.contains(index),
                    dissociateActions[index] ?: org.babyfish.jimmer.sql.DissociateAction.LAX,
                    propOverrides[index] ?: emptyMap(),
                    discriminatorIndexes.contains(index),
                    formulaIndexes.contains(index),
                    transientIndexes.contains(index),
                    transientResolverIndexes.contains(index),
                    serializedIndexes.contains(index),
                    formulaSqls[index],
                    formulaDependencyPaths[index] ?: emptyList(),
                    transientResolverFactories[index]
                )
                result.addProp(
                    prop,
                    builder.isId,
                    versionIndexes.contains(index),
                    logicalDeletedIndexes.contains(index),
                    keyIndexes.contains(index)
                )
            }
            val actualRoot = root ?: if (inheritanceStrategyValue != null) result else null
            val strategy = inheritanceStrategyValue
                ?: actualRoot?.inheritanceInfo?.strategy
                ?: org.babyfish.jimmer.sql.InheritanceType.SINGLE_TABLE
            val discProp = result.props.values.firstOrNull { it.isDiscriminator }
            result.initializeInheritance(
                inheritanceRootValue = actualRoot,
                inheritanceStrategyValue = strategy,
                joinedTableDissociateActionValue = joinedTableDissociateActionValue,
                discriminatorValueValue =
                    if (actualRoot != null && isInstantiableValue) {
                        discriminatorValueValue ?: type.simpleName
                    } else {
                        null
                    },
                discriminatorProp = discProp
            )
            register(result)
            return result
        }
    }
}

internal class DefaultImmutableType(
    override val version: String,
    override val kotlinClass: KClass<*>,
    override val superTypes: Set<ImmutableType>,
    override val draftFactory: ((DraftContext?, Any?) -> DraftSpi)?,
    private val isEntityValue: Boolean,
    private val isInstantiableValue: Boolean,
    private val isMappedSuperclassValue: Boolean,
    private val isEmbaddableValue: Boolean,
    private val tableNameValue: String? = null,
    private val microServiceNameValue: String? = null
) : ImmutableType {
    private var inheritanceRootField: ImmutableType? = null
    private var inheritanceInfoField: InheritanceInfo? = null
    private var discriminatorValueField: String? = null
    override val inheritanceRoot: ImmutableType? get() = inheritanceRootField
    override val inheritanceInfo: InheritanceInfo? get() = inheritanceInfoField
    override val discriminatorValue: String? get() = discriminatorValueField
    override val tableName: String? get() = tableNameValue
    override val microServiceName: String? get() = microServiceNameValue
    private val propList = mutableListOf<ImmutableProp>()
    private val propNameMap = mutableMapOf<String, ImmutableProp>()
    private val propIndexMap = mutableMapOf<Int, ImmutableProp>()
    private var idPropField: ImmutableProp? = null
    private var versionPropField: ImmutableProp? = null
    private var logicalDeletedPropField: ImmutableProp? = null
    private val keyPropsField = mutableListOf<ImmutableProp>()

    override val props: Map<String, ImmutableProp> get() = propNameMap
    override val idProp: ImmutableProp get() = idPropField ?: error("No id property in $kotlinClass")
    override val versionProp: ImmutableProp? get() = versionPropField
    override val declaredProps: Map<String, ImmutableProp> get() = propNameMap
    override val allTypes: Set<ImmutableType>
        get() = linkedSetOf<ImmutableType>().also { set ->
            set.add(this)
            for (superType in superTypes) set.addAll(superType.allTypes)
        }
    override val directDerivedTypes: Set<ImmutableType>
        get() = ImmutableType.registeredTypes()
            .filter { it !== this && it.superTypes.contains(this) }
            .toSet()
    override val allDerivedTypes: Set<ImmutableType>
        get() = linkedSetOf<ImmutableType>().also { set ->
            for (derived in directDerivedTypes) {
                set.add(derived)
                set.addAll(derived.allDerivedTypes)
            }
        }
    override val isEntity: Boolean get() = isEntityValue
    override val isInstantiable: Boolean get() = isInstantiableValue
    override val isMappedSuperclass: Boolean get() = isMappedSuperclassValue
    override val isEmbeddable: Boolean get() = isEmbaddableValue
    override val immutableAnnotation: Annotation? get() = null
    override val logicalDeletedProp: ImmutableProp? get() = logicalDeletedPropField
    override val keyProps: List<ImmutableProp> get() = keyPropsField
    override fun toString(): String =
        kotlinClass.qualifiedName ?: kotlinClass.simpleName ?: super.toString()

    internal fun addProp(
        prop: ImmutableProp,
        isId: Boolean = false,
        isVersion: Boolean = false,
        isLogicalDeleted: Boolean = false,
        isKey: Boolean = false
    ) {
        propList += prop
        propNameMap[prop.name] = prop
        propIndexMap[prop.id.asIndex()] = prop
        if (isId) idPropField = prop
        if (isVersion) versionPropField = prop
        if (isLogicalDeleted) logicalDeletedPropField = prop
        if (isKey) keyPropsField += prop
    }

    internal fun initializeInheritance(
        inheritanceRootValue: ImmutableType?,
        inheritanceStrategyValue: org.babyfish.jimmer.sql.InheritanceType,
        joinedTableDissociateActionValue: org.babyfish.jimmer.sql.JoinedTableDissociateAction,
        discriminatorValueValue: String?,
        discriminatorProp: ImmutableProp?
    ) {
        inheritanceRootField = inheritanceRootValue
        discriminatorValueField = discriminatorValueValue
        inheritanceInfoField = when {
            inheritanceRootValue == null -> null
            inheritanceRootValue !== this -> inheritanceRootValue.inheritanceInfo
            discriminatorProp != null -> InheritanceInfo(
                this,
                inheritanceStrategyValue,
                joinedTableDissociateActionValue,
                discriminatorProp
            )
            else -> null
        }
    }


}

private class NativePropBuilder(
    val name: String,
    val category: ImmutablePropCategory,
    val elementType: KClass<*>,
    val nullable: Boolean,
    val isId: Boolean
)

private class NativeImmutableProp(
    override val declaringType: ImmutableType,
    override val id: PropId,
    override val name: String,
    override val category: ImmutablePropCategory,
    override val elementClass: KClass<*>,
    override val isNullable: Boolean,
    override val isId: Boolean,
    override val converter: Converter<*, *>?,
    override val columnName: String?,
    override val enumValues: List<Enum<*>>?,
    override val enumSqlNames: List<String>?,
    private val mappedByName: String?,
    private val middleTable: String?,
    override val joinColumnName: String?,
    override val inverseJoinColumnName: String?,
    override val isLogicalDeleted: Boolean,
    override val dissociateAction: DissociateAction,
    override val embeddedColumnOverrides: Map<String, String> = emptyMap(),
    override val isDiscriminator: Boolean = false,
    override val isFormula: Boolean = false,
    override val isTransient: Boolean = false,
    private val hasResolver: Boolean = false,
    override val isSerialized: Boolean = false,
    override val formulaSql: String? = null,
    private val formulaDependencyPaths: List<List<String>> = emptyList(),
    override val transientResolverFactory: ((Any) -> Any)? = null
) : ImmutableProp {
    override val formulaDependencies: List<List<ImmutableProp>> by lazy {
        formulaDependencyPaths.map { path ->
            var owner = declaringType
            path.map { name ->
                val prop = owner.getProp(name)
                val target = prop.targetType
                if (target !== owner || prop.category == ImmutablePropCategory.REFERENCE ||
                    prop.category == ImmutablePropCategory.REFERENCE_LIST
                ) {
                    owner = target
                }
                prop
            }
        }
    }
    override val isList: Boolean get() = category == ImmutablePropCategory.SCALAR_LIST || category == ImmutablePropCategory.REFERENCE_LIST
    override val isAssociation: Boolean get() = category == ImmutablePropCategory.REFERENCE || category == ImmutablePropCategory.REFERENCE_LIST
    override val mappedBy: ImmutableProp? get() = mappedByName?.let { name -> targetType.props[name] }
    override val isMiddleTableDefinition: Boolean get() = middleTable != null
    override val middleTableName: String? get() = middleTable ?: mappedBy?.middleTableName
    override val targetType: ImmutableType get() = ImmutableType.tryGet(elementClass) ?: declaringType
    override fun hasTransientResolver(): Boolean = hasResolver

    internal fun cloneFor(owner: ImmutableType): NativeImmutableProp = NativeImmutableProp(
        owner,
        id,
        name,
        category,
        elementClass,
        isNullable,
        isId,
        converter,
        columnName,
        enumValues,
        enumSqlNames,
        mappedByName,
        middleTable,
        joinColumnName,
        inverseJoinColumnName,
        isLogicalDeleted,
        dissociateAction,
        embeddedColumnOverrides,
        isDiscriminator,
        isFormula,
        isTransient,
        hasResolver,
        isSerialized,
        formulaSql,
        formulaDependencyPaths,
        transientResolverFactory
    )

    override fun toString(): String = name
}
