package org.babyfish.jimmer.sql.runtime

import org.babyfish.jimmer.meta.ImmutableProp
import org.babyfish.jimmer.meta.ImmutablePropCategory
import org.babyfish.jimmer.meta.ImmutableType
import org.babyfish.jimmer.meta.TargetLevel
import org.babyfish.jimmer.meta.immutablePropIsLogicalDeleted
import org.babyfish.jimmer.meta.immutablePropIsReference
import org.babyfish.jimmer.sql.compat.PlatformClass
import org.babyfish.jimmer.sql.compat.immutableTypeOf
import org.babyfish.jimmer.sql.meta.MetadataStrategy
import kotlin.reflect.KClass

open class EntityManager private constructor(
    private val types: Map<ImmutableType, TypeInfo>
) {

    constructor(vararg classes: KClass<*>) : this(classes.toList())

    constructor(classes: Collection<KClass<*>>) : this(build(classes))

    constructor(vararg classes: PlatformClass<*>) :
        this(classes.map { immutableTypeOf(it).kotlinClass })

    constructor(classes: Collection<PlatformClass<*>>) :
        this(classes.map { immutableTypeOf(it).kotlinClass })

    fun getType(type: KClass<*>): ImmutableType =
        getTypeOrNull(type) ?: throw IllegalArgumentException(
            "The type \"$type\" is not managed by current EntityManager"
        )

    fun getTypeOrNull(type: KClass<*>): ImmutableType? =
        types.keys.firstOrNull { it.kotlinClass == type }

    fun getType(className: String): ImmutableType =
        getTypeOrNull(className) ?: throw IllegalArgumentException(
            "The class \"$className\" is not managed by current EntityManager"
        )

    fun getTypeOrNull(className: String): ImmutableType? =
        types.keys.firstOrNull {
            it.kotlinClass.qualifiedName == className || it.kotlinClass.simpleName == className
        }

    fun getType(type: PlatformClass<*>): ImmutableType =
        getType(immutableTypeOf(type).kotlinClass)

    fun getTypeOrNull(type: PlatformClass<*>): ImmutableType? =
        getTypeOrNull(immutableTypeOf(type).kotlinClass)

    fun getAllTypes(): Set<ImmutableType> = types.keys

    fun getAllTypes(microServiceName: String?): Set<ImmutableType> =
        if (microServiceName == null) {
            types.keys
        } else {
            types.keys.filterTo(linkedSetOf()) { it.microServiceName == microServiceName }
        }

    fun hasLogicalDeletedTypes(microServiceName: String?): Boolean {
        for (type in getAllTypes(microServiceName)) {
            if (type.props.values.any { immutablePropIsLogicalDeleted(it) }) {
                return true
            }
        }
        return false
    }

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

    fun isActiveMiddleTableProp(prop: ImmutableProp): Boolean =
        info(prop.declaringType).activeMiddleTableProps.contains(prop)

    fun validate(strategy: MetadataStrategy) {
        // Metadata validation is performed by database validators for a concrete connection.
    }

    private fun info(type: ImmutableType): TypeInfo =
        types[type] ?: throw IllegalArgumentException(
            "\"$type\" is not managed by current EntityManager"
        )

    private class TypeInfo {
        val implementationTypes: MutableList<ImmutableType> = mutableListOf()
        val directDerivedTypes: MutableList<ImmutableType> = mutableListOf()
        val allDerivedTypes: MutableList<ImmutableType> = mutableListOf()
        val backProps: MutableList<ImmutableProp> = mutableListOf()
        val activeMiddleTableProps: MutableSet<ImmutableProp> = mutableSetOf()
        var dissociationInfo: DissociationInfo? = null
    }

    companion object {
        fun combine(vararg entityManagers: EntityManager): EntityManager {
            val classes = linkedSetOf<KClass<*>>()
            for (manager in entityManagers) {
                for (type in manager.types.keys) {
                    classes += type.kotlinClass
                }
            }
            return EntityManager(classes)
        }

        private fun build(classes: Collection<KClass<*>>): Map<ImmutableType, TypeInfo> {
            val names = mutableSetOf<String>()
            for (clazz in classes) {
                val name = clazz.qualifiedName ?: clazz.simpleName ?: clazz.toString()
                if (!names.add(name)) {
                    throw IllegalArgumentException(
                        "Multiple classes with the same qualified name \"$name\" " +
                            "cannot be registered into the entity manager"
                    )
                }
            }
            val map = linkedMapOf<ImmutableType, TypeInfo>()
            for (clazz in classes) {
                val immutableType = ImmutableType.get(clazz)
                if (!immutableType.isEntity) {
                    throw IllegalArgumentException("\"$immutableType\" is not entity")
                }
                for (type in immutableType.allTypes) {
                    map.getOrPut(type) { TypeInfo() }
                }
            }
            for (entry in map) {
                val type = entry.key
                val info = entry.value
                if (type.isMappedSuperclass) {
                    for (other in map.keys) {
                        if (other !== type && other.allTypes.contains(type)) {
                            info.implementationTypes += other
                        }
                    }
                } else {
                    for (other in map.keys) {
                        if (other !== type && other.allTypes.contains(type)) {
                            info.allDerivedTypes += other
                            if (other.superTypes.contains(type)) {
                                info.directDerivedTypes += other
                            }
                        }
                    }
                }
                for (prop in type.props.values) {
                    if (prop.isMiddleTableDefinition) {
                        info.activeMiddleTableProps += prop
                    }
                    val target = prop.targetType
                    if (target !== type &&
                        (immutablePropIsReference(prop, TargetLevel.PERSISTENT) ||
                            prop.category == ImmutablePropCategory.REFERENCE ||
                            prop.category == ImmutablePropCategory.REFERENCE_LIST)
                    ) {
                        map[target]?.backProps?.add(prop)
                    }
                }
            }
            for (info in map.values) {
                if (info.activeMiddleTableProps.isNotEmpty() || info.backProps.isNotEmpty()) {
                    info.dissociationInfo = DissociationInfo(
                        info.activeMiddleTableProps.toList(),
                        info.backProps.toList()
                    )
                }
            }
            return map
        }
    }
}
