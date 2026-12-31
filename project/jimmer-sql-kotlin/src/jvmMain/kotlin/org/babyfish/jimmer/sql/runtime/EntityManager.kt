package org.babyfish.jimmer.sql.runtime

import org.babyfish.jimmer.lang.Lazy
import org.babyfish.jimmer.meta.ImmutableProp
import org.babyfish.jimmer.meta.ImmutableType
import org.babyfish.jimmer.meta.InheritanceInfo
import org.babyfish.jimmer.meta.LogicalDeletedInfo
import org.babyfish.jimmer.meta.ModelException
import org.babyfish.jimmer.meta.TargetLevel
import org.babyfish.jimmer.meta.impl.AbstractImmutableTypeImpl
import org.babyfish.jimmer.sql.InheritanceType
import org.babyfish.jimmer.sql.JoinTable
import org.babyfish.jimmer.sql.ManyToMany
import org.babyfish.jimmer.sql.ManyToOne
import org.babyfish.jimmer.sql.OneToMany
import org.babyfish.jimmer.sql.OneToOne
import org.babyfish.jimmer.sql.association.meta.AssociationType
import org.babyfish.jimmer.sql.meta.ColumnDefinition
import org.babyfish.jimmer.sql.meta.MetadataStrategy
import org.babyfish.jimmer.sql.meta.MiddleTable
import org.babyfish.jimmer.sql.meta.Storage
import org.babyfish.jimmer.sql.meta.impl.DatabaseIdentifiers
import org.babyfish.jimmer.sql.meta.impl.MetaCache
import org.slf4j.Logger
import org.slf4j.LoggerFactory
import java.io.BufferedReader
import java.io.IOException
import java.io.InputStreamReader
import java.util.ArrayList
import java.util.Collections
import java.util.HashMap
import java.util.HashSet
import java.util.LinkedHashMap
import java.util.LinkedHashSet
import java.util.Objects
import java.util.function.Function
import java.util.function.Predicate
import java.util.function.Supplier
import java.util.stream.Collectors

open class EntityManager {

    @Volatile
    private var data: Data

    constructor(vararg classes: Class<*>) : this(classes.asList())

    constructor(classes: Collection<@JvmSuppressWildcards Class<*>>) {
        var normalizedClasses: Collection<Class<*>> = classes
        if (normalizedClasses !is Set<*>) {
            normalizedClasses = LinkedHashSet(normalizedClasses)
        }
        val qualifiedNames = HashSet<String>()
        for (clazz in normalizedClasses) {
            if (!qualifiedNames.add(clazz.name)) {
                throw IllegalArgumentException(
                    "Multiple classes with the same qualified name \"" +
                        clazz.name +
                        "\" but belonging to different class loaders " +
                        "cannot be registered into the entity manager"
                )
            }
        }
        val map = LinkedHashMap<ImmutableType, ImmutableTypeInfo>()
        for (clazz in normalizedClasses) {
            val immutableType = ImmutableType.get(clazz)
            if (!immutableType.isEntity) {
                throw IllegalArgumentException(
                    "\"" +
                        immutableType +
                        "\" is not entity"
                )
            }
            for (type in immutableType.allTypes) {
                map[type] = ImmutableTypeInfo()
            }
        }
        for (e in map.entries) {
            val type = e.key
            val info = e.value
            if (type.isMappedSuperclass) {
                for (otherType in map.keys) {
                    if (isImplementationType(type, otherType)) {
                        info.implementationTypes.add(otherType)
                    }
                }
            } else {
                for (otherType in map.keys) {
                    if (type !== otherType && type.isAssignableFrom(otherType)) {
                        info.allDerivedTypes.add(otherType)
                        if (otherType.superTypes.contains(type)) {
                            info.directDerivedTypes.add(otherType)
                        }
                    }
                }
                for (prop in type.props.values) {
                    val targetType = prop.targetType
                    if (targetType != null && targetType.isEntity && !prop.isRemote) {
                        val targetInfo = map[targetType]
                        if (targetInfo == null) {
                            throw IllegalArgumentException(
                                "The target type \"" +
                                    targetType +
                                    "\" of the non-remote property \"" +
                                    prop +
                                    "\" is not manged by the current entity manager"
                            )
                        }
                        for (targetEntry in map.entries) {
                            val backPropOwnerType = targetEntry.key
                            if (backPropOwnerType.isEntity && isBackPropOwnerType(backPropOwnerType, targetType)) {
                                addBackProp(targetEntry.value, prop)
                            }
                        }
                    }
                }
            }
        }
        for (e in map.entries) {
            if (!e.key.isEntity) {
                continue
            }
            val props = ArrayList<ImmutableProp>()
            val backProps = ArrayList<ImmutableProp>()
            var hasInverseLocalAssociation = false
            for (prop in e.key.props.values) {
                if (prop.isRemote) {
                    continue
                }
                if (prop.mappedBy != null) {
                    hasInverseLocalAssociation = true
                    continue
                }
                if (prop.isMiddleTableDefinition) {
                    props.add(prop)
                }
            }
            if (hasInverseLocalAssociation) {
                for (backProp in e.value.backProps) {
                    if (backProp.mappedBy != null || backProp.isRemote) {
                        continue
                    }
                    if (backProp.isMiddleTableDefinition) {
                        backProps.add(backProp)
                    } else if (backProp.isReference(TargetLevel.PERSISTENT) && backProp.isColumnDefinition) {
                        backProps.add(backProp)
                    }
                }
            }
            if (props.isNotEmpty() || backProps.isNotEmpty()) {
                e.value.dissociationInfo = DissociationInfo(
                    Collections.unmodifiableList(props),
                    Collections.unmodifiableList(backProps)
                )
            }
        }
        for (info in map.values) {
            info.implementationTypes = Collections.unmodifiableList(info.implementationTypes)
            info.directDerivedTypes = Collections.unmodifiableList(info.directDerivedTypes)
            info.allDerivedTypes = Collections.unmodifiableList(info.allDerivedTypes)
            info.backProps = Collections.unmodifiableList(
                ArrayList(
                    info.backProps.sortedBy { it.toString() }
                )
            )
        }
        val finalMap: Map<ImmutableType, ImmutableTypeInfo> = Collections.unmodifiableMap(map)
        val typeMapByClassName = HashMap<String, ImmutableType>((finalMap.size * 4 + 2) / 3)
        for (type in finalMap.keys) {
            typeMapByClassName[type.javaClass.name] = type
        }
        this.data = Data(finalMap, typeMapByClassName)
    }

    fun getAllTypes(microServiceName: String?): Set<ImmutableType> {
        if (microServiceName == null) {
            return data.map.keys
        }
        val set: MutableSet<ImmutableType> =
            if (microServiceName.isEmpty()) {
                LinkedHashSet((data.map.size * 4 + 2) / 3)
            } else {
                LinkedHashSet()
            }
        for (type in data.map.keys) {
            if (type.microServiceName == microServiceName) {
                set.add(type)
            }
        }
        return set
    }

    fun hasLogicalDeletedTypes(microServiceName: String?): Boolean =
        data.microServiceNamesWithLogicalDeletedTypes.contains(microServiceName)

    fun getImplementationTypes(type: ImmutableType): List<ImmutableType> =
        info(type).implementationTypes

    fun getDirectDerivedTypes(type: ImmutableType): List<ImmutableType> =
        info(type).directDerivedTypes

    fun getAllDerivedTypes(type: ImmutableType): List<ImmutableType> =
        info(type).allDerivedTypes

    fun getAllBackProps(type: ImmutableType): List<ImmutableProp> =
        info(type).backProps

    fun getDissociationInfo(type: ImmutableType): DissociationInfo? =
        info(type).dissociationInfo

    private fun info(type: ImmutableType): ImmutableTypeInfo {
        val currentData = data
        var info = currentData.map[type]
        if (info == null) {
            val oldType = currentData.typeMapByClassName[type.javaClass.name]
            if (oldType != null) {
                LOGGER.info(
                    "You seem to be using spring-dev-tools (or other multi-ClassLoader technology), " +
                        "so that some entity metadata changes but the ORM's entire metadata graph " +
                        "is not updated, now try to reload the EntityManager."
                )
                try {
                    reload(type)
                } catch (ex: RuntimeException) {
                    throw IllegalStateException(
                        "You seem to be using spring-dev-tools (or other multi-ClassLoader technology), " +
                            "so that some entity metadata changes but the ORM's entire metadata graph " +
                            "is not updated, jimmer try to reload the EntityManager but meet some problem.",
                        ex
                    )
                } catch (ex: Error) {
                    throw IllegalStateException(
                        "You seem to be using spring-dev-tools (or other multi-ClassLoader technology), " +
                            "so that some entity metadata changes but the ORM's entire metadata graph " +
                            "is not updated, jimmer try to reload the EntityManager but meet some problem.",
                        ex
                    )
                }
                info = this.data.map[type]
            }
            if (info == null) {
                throw IllegalArgumentException(
                    "\"" + type + "\" is not managed by current EntityManager"
                )
            }
        }
        return info!!
    }

    @Synchronized
    private fun reload(immutableType: ImmutableType) {
        if (data.map.containsKey(immutableType)) {
            return
        }
        val newEntityManager = fromResources(
            immutableType.javaClass.classLoader,
            null
        )
        data = newEntityManager.data
    }

    private fun isImplementationType(mappedSuperClass: ImmutableType, type: ImmutableType): Boolean {
        if (!mappedSuperClass.isMappedSuperclass) {
            throw AssertionError("Internal bug")
        }
        if (!type.isEntity) {
            return false
        }
        if (!mappedSuperClass.isAssignableFrom(type)) {
            return false
        }
        for (superType in type.superTypes) {
            if (superType.isMappedSuperclass) {
                return true
            }
        }
        return false
    }

    fun isActiveMiddleTableProp(prop: ImmutableProp): Boolean =
        data.activeMiddleTableProps.contains(prop)

    fun getTypeMapByServiceAndTable(
        microServiceName: String?,
        tableName: String?,
        strategy: MetadataStrategy
    ): Map<List<Any?>?, ImmutableType> {
        val serviceName: String =
            microServiceName ?: throw NullPointerException("`microServiceName` cannot be null")
        var comparableTableName: String = DatabaseIdentifiers.comparableIdentifier(
            tableName ?: throw NullPointerException("`tableName` cannot be null")
        )
        while (true) {
            val type = data.getTypeMap(strategy)[Key(serviceName, comparableTableName)]
            if (type != null) {
                return type
            }
            val index = comparableTableName.indexOf('.')
            if (index == -1) {
                break
            }
            comparableTableName = comparableTableName.substring(index + 1)
            if (comparableTableName.isEmpty()) {
                break
            }
        }
        return Collections.emptyMap()
    }

    fun validate(strategy: MetadataStrategy) {
        data.getTypeMap(strategy)
    }

    private class ImmutableTypeInfo {

        // For mapped super class
        var implementationTypes: MutableList<ImmutableType> = ArrayList()

        // For entity
        var directDerivedTypes: MutableList<ImmutableType> = ArrayList()

        // For entity
        var allDerivedTypes: MutableList<ImmutableType> = ArrayList()

        // For entity
        var backProps: MutableList<ImmutableProp> = ArrayList()

        // For entity
        var dissociationInfo: DissociationInfo? = null
    }

    private class Key(
        val microServiceName: String,
        val tableName: String
    ) {

        override fun equals(other: Any?): Boolean {
            if (this === other) return true
            if (other !is Key) return false
            val key = other
            return microServiceName == key.microServiceName && tableName == key.tableName
        }

        override fun hashCode(): Int =
            Objects.hash(microServiceName, tableName)

        override fun toString(): String =
            "Key{" +
                "microServiceName='" + microServiceName + '\'' +
                ", tableName='" + tableName + '\'' +
                '}'
    }

    private class Data(
        val map: Map<ImmutableType, ImmutableTypeInfo>,
        val typeMapByClassName: Map<String, ImmutableType>
    ) {

        val microServiceNamesWithLogicalDeletedTypes: Set<String>

        val typeMapCache: MetaCache<Map<Key, Map<List<Any?>?, ImmutableType>>> =
            MetaCache(Function { strategy -> createTypeMap(strategy) }, 128)

        val activeMiddleTableProps: MutableSet<ImmutableProp> = HashSet()

        init {
            var namesWithLogicalDeletedTypes: MutableSet<String>? = null
            for (type in map.keys) {
                if (type.logicalDeletedInfo != null) {
                    if (namesWithLogicalDeletedTypes == null) {
                        namesWithLogicalDeletedTypes = HashSet()
                    }
                    namesWithLogicalDeletedTypes.add(type.microServiceName)
                }
            }
            this.microServiceNamesWithLogicalDeletedTypes =
                namesWithLogicalDeletedTypes ?: Collections.emptySet()
        }

        fun getTypeMap(strategy: MetadataStrategy): Map<Key, Map<List<Any?>?, ImmutableType>> =
            typeMapCache.get(strategy)

        private fun createTypeMap(strategy: MetadataStrategy): Map<Key, Map<List<Any?>?, ImmutableType>> {
            val typeMap: MutableMap<Key, MutableMap<List<Any?>?, ImmutableType>> =
                createRawTypeMap(strategy)
            for (e in typeMap.entries) {
                val subMap = e.value
                if (subMap.size == 1) {
                    val uniqueEntry = subMap.entries.iterator().next()
                    @Suppress("UNCHECKED_CAST")
                    e.setValue(
                        Collections.singletonMap(uniqueEntry.key, uniqueEntry.value) as MutableMap<List<Any?>?, ImmutableType>
                    )
                    activeAssociationType(uniqueEntry.value, strategy)
                } else {
                    val nullValueType = subMap[null] as AssociationType?
                    if (nullValueType != null &&
                        !nullValueType.baseProp.getStorage<MiddleTable>(strategy)!!.isReadonly
                    ) {
                        throw ModelException(
                            "Illegal property \"" +
                                nullValueType.baseProp +
                                "\", its join table must be readonly because it is mixed result the associations " +
                                subMap.entries
                                    .stream()
                                    .filter { it.key != null }
                                    .map { "\"" + (it.value as AssociationType).baseProp + "\"" }
                                    .collect(Collectors.joining(", "))
                        )
                    }
                    for (nestedEntry in subMap.entries) {
                        val filteredValues = nestedEntry.key
                        val associationType = nestedEntry.value as AssociationType
                        if (filteredValues != null) {
                            if (filteredValues.size == 1) {
                                activeAssociationType(nestedEntry.value, strategy)
                            } else {
                                for (filteredValue in filteredValues) {
                                    val singleFilteredValueType =
                                        subMap[Collections.singletonList(filteredValue)] as AssociationType?
                                    if (singleFilteredValueType == null) {
                                        throw IllegalArgumentException(
                                            "Illegal property \"" +
                                                associationType.baseProp +
                                                "\", it has multiple filtered values, \"" +
                                                filteredValue +
                                                "\" is one of them " +
                                                "but there is no other association based on the same middle table " +
                                                "with that single filter value."
                                        )
                                    }
                                }
                            }
                        }
                    }
                    @Suppress("UNCHECKED_CAST")
                    e.setValue(
                        Collections.unmodifiableMap(subMap) as MutableMap<List<Any?>?, ImmutableType>
                    )
                }
            }

            typeMap.putAll(EntityManager.createAliasTypeMap(typeMap))
            return typeMap
        }

        private fun createRawTypeMap(
            strategy: MetadataStrategy
        ): MutableMap<Key, MutableMap<List<Any?>?, ImmutableType>> {
            val typeMap = LinkedHashMap<Key, MutableMap<List<Any?>?, ImmutableType>>()
            for (type in map.keys) {
                if (!type.isEntity) {
                    continue
                }
                val tableName = DatabaseIdentifiers.comparableIdentifier(type.getTableName(strategy))
                val microServiceName = type.microServiceName
                var key = Key(microServiceName, tableName)
                var subTypeMap = typeMap.getOrPut(key) { LinkedHashMap() }
                var conflictType: ImmutableType? = subTypeMap.put(null, type)
                if (conflictType != null) {
                    val rootType = EntityManager.sharedSingleTableRoot(conflictType, type)
                    if (rootType == null) {
                        EntityManager.tableSharedBy(key, conflictType, type, null)
                    } else {
                        subTypeMap[null] = rootType
                    }
                }
                for (prop in type.props.values) {
                    if (prop.isMiddleTableDefinition) {
                        val associationType = AssociationType.of(prop)
                        val middleTable = prop.getStorage<MiddleTable>(strategy)!!
                        val filteredValues: List<Any?>? =
                            if (middleTable.filterInfo != null) middleTable.filterInfo!!.values else null
                        val middleTableName = DatabaseIdentifiers.comparableIdentifier(middleTable.tableName)
                        key = Key(microServiceName, middleTableName)
                        subTypeMap = typeMap.getOrPut(key) { LinkedHashMap() }
                        if (filteredValues != null) {
                            conflictType = subTypeMap[null]
                            if (conflictType != null && conflictType !is AssociationType) {
                                EntityManager.tableSharedBy(key, conflictType, associationType, null)
                            }
                        }
                        conflictType = subTypeMap[filteredValues]
                        if (conflictType != null) {
                            EntityManager.tableSharedBy(key, conflictType, associationType, filteredValues)
                        }
                        if (subTypeMap.isNotEmpty()) {
                            EntityManager.validateMiddleTableCompatibility(
                                subTypeMap.values.iterator().next() as AssociationType,
                                associationType,
                                microServiceName,
                                strategy
                            )
                        }
                        subTypeMap[filteredValues] = associationType
                    }
                }
            }
            for (type in map.keys) {
                if (!type.isEntity) {
                    continue
                }
                (type as AbstractImmutableTypeImpl).validateColumnUniqueness(strategy)
                for (prop in type.props.values) {
                    if (!prop.isNullable && prop.isReference(TargetLevel.ENTITY) && !prop.isTransient) {
                        val storage: Storage? = prop.getStorage(strategy)
                        if (prop.isRemote) {
                            throw ModelException(
                                "Illegal reference association property \"" +
                                    prop +
                                    "\", it must be nullable because it is remote association" +
                                    ". If you only want let user cannot save null reference, " +
                                    "please specify the `inputNotNull` of " +
                                    (
                                        if ((prop.associationAnnotation!! as java.lang.annotation.Annotation).annotationType() == OneToOne::class.java) {
                                            OneToOne::class.java
                                        } else {
                                            ManyToOne::class.java
                                        }
                                    ).name
                            )
                        } else if (storage is ColumnDefinition) {
                            val isForeignKey = storage.isForeignKey
                            if (!isForeignKey) {
                                throw ModelException(
                                    "Illegal reference association property \"" +
                                        prop +
                                        "\", it must be nullable because it is based on FAKE foreign key" +
                                        ". If you only want let user cannot save null reference, " +
                                        "please specify the `inputNotNull` of " +
                                        (
                                            if ((prop.associationAnnotation!! as java.lang.annotation.Annotation).annotationType() == OneToOne::class.java) {
                                                OneToOne::class.java
                                            } else {
                                                ManyToOne::class.java
                                            }
                                        ).name
                                )
                            }
                        } else if (storage is MiddleTable) {
                            val isForeignKey = storage.targetColumnDefinition.isForeignKey
                            if (!isForeignKey) {
                                throw ModelException(
                                    "Illegal reference association property \"" +
                                        prop +
                                        "\", it must be nullable because it is based on middle table " +
                                        "whose target column is FAKE foreign key" +
                                        ". If you only want let user cannot save null reference, " +
                                        "please specify the `inputNotNull` of " +
                                        (
                                            if ((prop.associationAnnotation!! as java.lang.annotation.Annotation).annotationType() == OneToOne::class.java) {
                                                OneToOne::class.java
                                            } else {
                                                ManyToOne::class.java
                                            }
                                        ).name
                                )
                            }
                        }
                    }
                }
            }
            for (type in map.keys) {
                if (type.isEntity && type.superTypes.isNotEmpty()) {
                    val superPropMap = HashMap<String, ImmutableProp>()
                    for (superType in type.superTypes) {
                        for (superProp in superType.props.values) {
                            val conflictProp = superPropMap.put(superProp.name, superProp)
                            if (conflictProp != null) {
                                val storage1: Storage? = conflictProp.getStorage(strategy)
                                val storage2: Storage? = superProp.getStorage(strategy)
                                if (storage1 != storage2) {
                                    throw ModelException(
                                        "Illegal entity type \"" +
                                            type +
                                            "\", conflict super properties \"" +
                                            conflictProp +
                                            "\" and \"" +
                                            superProp +
                                            "\", the storage of the first one is " +
                                            storage1 +
                                            " but the storage of the second one is " +
                                            storage2
                                    )
                                }
                            }
                        }
                    }
                }
            }
            return typeMap
        }

        private fun activeAssociationType(type: ImmutableType, strategy: MetadataStrategy) {
            if (type !is AssociationType) {
                return
            }
            val prop = type.baseProp
            activeMiddleTableProps.add(prop)
            val opposite = prop.opposite
            if (opposite != null) {
                activeMiddleTableProps.add(opposite)
            }
        }
    }

    companion object {

        private val LOGGER: Logger = LoggerFactory.getLogger(EntityManager::class.java)

        @JvmStatic
        fun combine(vararg entityManagers: EntityManager): EntityManager {
            if (entityManagers.isEmpty()) {
                throw IllegalArgumentException("No entity managers")
            }
            if (entityManagers.size == 1) {
                return entityManagers[0]
            }
            val classes = LinkedHashSet<Class<*>>()
            for (entityManager in entityManagers) {
                for (type in entityManager.getAllTypes(null)) {
                    if (type.isEntity) {
                        classes.add(type.javaClass)
                    }
                }
            }
            return EntityManager(classes)
        }

        @JvmStatic
        fun fromResources(
            classLoader: ClassLoader?,
            predicate: Predicate<Class<*>>?
        ): EntityManager {
            var loader = classLoader
            if (loader == null) {
                loader = Thread.currentThread().contextClassLoader
                if (loader == null) {
                    loader = EntityManager::class.java.classLoader
                }
            }
            val effectiveLoader = loader!!

            val classes = LinkedHashSet<Class<*>>()
            try {
                val urls = effectiveLoader.getResources("META-INF/jimmer/entities")
                while (urls.hasMoreElements()) {
                    val url = urls.nextElement()
                    try {
                        BufferedReader(InputStreamReader(url.openStream())).use { reader ->
                            while (true) {
                                val line = reader.readLine() ?: break
                                val className = line.trim()
                                if (className.isNotEmpty()) {
                                    val clazz: Class<*>
                                    try {
                                        clazz = Class.forName(className, true, effectiveLoader)
                                    } catch (ex: ClassNotFoundException) {
                                        throw IllegalStateException(
                                            "Cannot parse class name \"" +
                                                className +
                                                "\" in \"META-INF/jimmer/entities\"",
                                            ex
                                        )
                                    }
                                    if (predicate == null || predicate.test(clazz)) {
                                        classes.add(clazz)
                                    }
                                }
                            }
                        }
                    } catch (ex: IOException) {
                        throw IllegalStateException("Failed to load resource \"$url\"", ex)
                    }
                }
            } catch (ex: IOException) {
                throw IllegalStateException("Failed to load resources \"META-INF/jimmer/entities\"", ex)
            }
            return EntityManager(classes)
        }

        @JvmStatic
        private fun isBackPropOwnerType(backPropOwnerType: ImmutableType, targetType: ImmutableType): Boolean {
            if (backPropOwnerType === targetType) {
                return true
            }
            val ownerInheritanceInfo = backPropOwnerType.inheritanceInfo
            val targetInheritanceInfo = targetType.inheritanceInfo
            return ownerInheritanceInfo != null &&
                targetInheritanceInfo != null &&
                ownerInheritanceInfo.rootType === targetInheritanceInfo.rootType
        }

        @JvmStatic
        private fun addBackProp(info: ImmutableTypeInfo, prop: ImmutableProp) {
            if (!info.backProps.contains(prop)) {
                info.backProps.add(prop)
            }
        }

        @JvmStatic
        private fun tableSharedBy(
            key: Key,
            type1: ImmutableType,
            type2: ImmutableType,
            filteredValues: List<Any?>?
        ) {
            val microServiceDescription =
                if (key.microServiceName.isEmpty()) {
                    ""
                } else {
                    "in the microservice \"" + key.microServiceName + "\", "
                }
            if (type1 is AssociationType && type2 is AssociationType) {
                if (type1.sourceType === type2.targetType &&
                    type1.targetType === type2.sourceType
                ) {
                    throw IllegalArgumentException(
                        "Illegal entity manager, " +
                            microServiceDescription +
                            "the table \"" +
                            key.tableName +
                            "\" is shared by both \"" +
                            type1 +
                            "\" and \"" +
                            type2 +
                            "\". These two associations seem to form a bidirectional association, " +
                            "if so, please make one of them real (using \"@" +
                            JoinTable::class.java.name +
                            "\") and the other image (specify `mappedBy` of @\"" +
                            OneToOne::class.java.name +
                            "\", \"@" + OneToMany::class.java.name +
                            "\" or \"" + ManyToMany::class.java.name +
                            "\")"
                    )
                }
            }
            throw IllegalArgumentException(
                "Illegal entity manager, " +
                    microServiceDescription +
                    "the table \"" +
                    key.tableName +
                    "\" is shared by both \"" +
                    type1 +
                    "\" and \"" +
                    type2 +
                    "\"" +
                    (if (filteredValues != null) " with the same join table filtered values: $filteredValues" else "")
            )
        }

        @JvmStatic
        private fun sharedSingleTableRoot(type1: ImmutableType, type2: ImmutableType): ImmutableType? {
            val info1: InheritanceInfo? = type1.inheritanceInfo
            val info2: InheritanceInfo? = type2.inheritanceInfo
            if (info1 != null &&
                info2 != null &&
                info1.strategy == InheritanceType.SINGLE_TABLE &&
                info2.strategy == InheritanceType.SINGLE_TABLE &&
                info1.rootType === info2.rootType
            ) {
                return info1.rootType
            }
            return null
        }

        @JvmStatic
        private fun validateMiddleTableCompatibility(
            type1: AssociationType,
            type2: AssociationType,
            microServiceName: String,
            strategy: MetadataStrategy
        ): Boolean {
            val middleTable1: MiddleTable = type1.baseProp.getStorage<MiddleTable>(strategy)!!
            val middleTable2: MiddleTable = type2.baseProp.getStorage<MiddleTable>(strategy)!!
            val prefix = Lazy(Supplier {
                "The middle table \"" +
                    middleTable1.tableName +
                    "\"" +
                    (if (microServiceName.isEmpty()) "" else " in the microservice \"$microServiceName\" ") +
                    "cannot be shared by \"" +
                    type1 +
                    "\" and \"" +
                    type2 +
                    "\" by different filter values, "
            })
            val sameColumns: Boolean =
                middleTable1.columnDefinition.toColumnNames()
                    .equals(middleTable2.columnDefinition.toColumnNames()) &&
                    middleTable1.targetColumnDefinition.toColumnNames()
                        .equals(middleTable2.targetColumnDefinition.toColumnNames())
            val inverseJoinColumns: Boolean =
                middleTable1.columnDefinition.toColumnNames()
                    .equals(middleTable2.targetColumnDefinition.toColumnNames()) &&
                    middleTable1.targetColumnDefinition.toColumnNames()
                        .equals(middleTable2.columnDefinition.toColumnNames())
            if (!sameColumns && !inverseJoinColumns) {
                throw ModelException(
                    prefix.get() + "the foreign columns are not same"
                )
            }
            val ldi1: LogicalDeletedInfo? = middleTable1.logicalDeletedInfo
            val ldi2: LogicalDeletedInfo? = middleTable2.logicalDeletedInfo
            if ((ldi1 == null) != (ldi2 == null)) {
                throw ModelException(
                    prefix.get() + "one of them declares the logical deleted filter and the other one does not"
                )
            }
            if (ldi1 != null) {
                val ldi2nn: LogicalDeletedInfo = ldi2!!
                val ldi1ColumnName = ldi1.columnName
                val ldi2ColumnName = ldi2nn.columnName
                if (DatabaseIdentifiers.comparableIdentifier(ldi1ColumnName!!) !=
                    DatabaseIdentifiers.comparableIdentifier(ldi2ColumnName!!)
                ) {
                    throw ModelException(
                        prefix.get() +
                            "the logical deleted column of \"" +
                            type1 +
                            "\" is \"" +
                            ldi1ColumnName +
                            "\" but the logical deleted column of \"" +
                            type2 +
                            "\" is \"" +
                            ldi2ColumnName +
                            "\""
                    )
                }
                if (ldi1.type !== ldi2nn.type) {
                    throw ModelException(
                        prefix.get() +
                            "the type of the logical deleted column of \"" +
                            type1 +
                            "\" is \"" +
                            ldi1.type.name +
                            "\" but the type of the logical deleted column of \"" +
                            type2 +
                            "\" is \"" +
                            ldi2nn.type.name +
                            "\""
                    )
                }
                if (ldi1.generatorType !== ldi2nn.generatorType) {
                    throw ModelException(
                        prefix.get() +
                            "the generator type of the logical deleted column of \"" +
                            type1 +
                            "\" is \"" +
                            ldi1.generatorType!!.name +
                            "\" but the generator type of the logical deleted column of \"" +
                            type2 +
                            "\" is \"" +
                            ldi2nn.generatorType!!.name +
                            "\""
                    )
                }
                if (!Objects.equals(ldi1.generatorRef, ldi2nn.generatorRef)) {
                    throw ModelException(
                        prefix.get() +
                            "the generator ref of the logical deleted column of \"" +
                            type1 +
                            "\" is \"" +
                            ldi1.generatorRef +
                            "\" but the generator ref of the logical deleted column of \"" +
                            type2 +
                            "\" is \"" +
                            ldi2nn.generatorRef +
                            "\""
                    )
                }
            }
            val fi1 = middleTable1.filterInfo
            val fi2 = middleTable2.filterInfo
            if (fi1 != null && fi2 != null) {
                if (DatabaseIdentifiers.comparableIdentifier(fi1.columnName) !=
                    DatabaseIdentifiers.comparableIdentifier(fi2.columnName)
                ) {
                    throw ModelException(
                        prefix.get() +
                            "the filtered column of \"" +
                            type1 +
                            "\" is \"" +
                            fi1.columnName +
                            "\" but the filtered columns of \"" +
                            type2 +
                            "\" is \"" +
                            fi2.columnName +
                            "\""
                    )
                }
                if (fi1.type !== fi2.type) {
                    throw ModelException(
                        prefix.get() +
                            "the type of the filtered column of \"" +
                            type1 +
                            "\" is \"" +
                            fi1.type.name +
                            "\" but the type of the filtered column of \"" +
                            type2 +
                            "\" is \"" +
                            fi2.type.name +
                            "\""
                    )
                }
            }
            return inverseJoinColumns
        }

        @JvmStatic
        private fun createAliasTypeMap(
            rawTypeMap: Map<Key, MutableMap<List<Any?>?, ImmutableType>>
        ): MutableMap<Key, MutableMap<List<Any?>?, ImmutableType>> {
            val aliasTypeMap = LinkedHashMap<Key, MutableMap<List<Any?>?, ImmutableType>>()
            val ambiguousAliasKeys = HashSet<Key>()
            for (e in rawTypeMap.entries) {
                addAliasTypeMap(e.key, e.value, rawTypeMap, aliasTypeMap, ambiguousAliasKeys)
            }
            return aliasTypeMap
        }

        @JvmStatic
        private fun addAliasTypeMap(
            rawKey: Key,
            subMap: MutableMap<List<Any?>?, ImmutableType>,
            rawTypeMap: Map<Key, MutableMap<List<Any?>?, ImmutableType>>,
            aliasTypeMap: MutableMap<Key, MutableMap<List<Any?>?, ImmutableType>>,
            ambiguousAliasKeys: MutableSet<Key>
        ) {
            var tableName = rawKey.tableName
            while (true) {
                val index = tableName.indexOf('.')
                if (index == -1) {
                    break
                }
                tableName = tableName.substring(index + 1)
                val aliasKey = Key(rawKey.microServiceName, tableName)
                if (ambiguousAliasKeys.contains(aliasKey)) {
                    continue
                }
                val conflictMap = rawTypeMap[aliasKey]
                if (conflictMap != null && conflictMap !== subMap) {
                    EntityManager.tableSharedBy(aliasKey, firstType(conflictMap), firstType(subMap), null)
                }
                val existing = aliasTypeMap[aliasKey]
                if (existing != null && existing !== subMap) {
                    aliasTypeMap.remove(aliasKey)
                    ambiguousAliasKeys.add(aliasKey)
                } else if (existing == null) {
                    aliasTypeMap[aliasKey] = subMap
                }
            }
        }

        @JvmStatic
        private fun firstType(subMap: Map<List<Any?>?, ImmutableType>): ImmutableType =
            subMap.values.iterator().next()
    }
}
