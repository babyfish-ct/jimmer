package org.babyfish.jimmer.meta

import org.babyfish.jimmer.sql.InheritanceType
import org.babyfish.jimmer.sql.JoinedTableDissociateAction
import java.util.ArrayList
import java.util.Collections
import java.util.LinkedHashMap

class InheritanceInfo(
    val rootType: ImmutableType,
    val strategy: InheritanceType,
    val joinedTableDissociateAction: JoinedTableDissociateAction,
    val discriminatorProp: ImmutableProp
) {

    fun getDiscriminatorProp(type: ImmutableType): ImmutableProp {
        if (!rootType.isAssignableFrom(type)) {
            throw IllegalArgumentException(
                "The type \"$type\" does not belong to the inheritance hierarchy of \"$rootType\""
            )
        }
        val prop = type.props[discriminatorProp.name]
        if (prop == null ||
            !prop.isDiscriminator ||
            prop.toOriginal() !== discriminatorProp.toOriginal()
        ) {
            throw IllegalArgumentException(
                "The type \"$type\" does not have the discriminator property \"" +
                    discriminatorProp.name +
                    "\" of \"" +
                    rootType +
                    "\""
            )
        }
        return prop
    }

    val concreteTypes: Collection<ImmutableType>
        get() = getConcreteTypes(rootType)

    fun getConcreteTypes(baseType: ImmutableType): Collection<ImmutableType> {
        if (!rootType.isAssignableFrom(baseType)) {
            throw IllegalArgumentException(
                "The type \"$baseType\" does not belong to the inheritance hierarchy of \"$rootType\""
            )
        }
        val types = ArrayList<ImmutableType>()
        if (baseType.isInstantiable) {
            types.add(baseType)
        }
        types.addAll(baseType.allDerivedTypes)
        types.removeAll { !it.isInstantiable }
        types.sortWith(compareBy { it.javaClass.name })
        return Collections.unmodifiableList(types)
    }

    fun isPropAvailableInTable(prop: ImmutableProp, tableType: ImmutableType): Boolean {
        if (strategy != InheritanceType.JOINED) {
            return true
        }
        if (prop.isId || prop.toOriginal().isId) {
            return true
        }
        return isDeclaringTypeAvailableInTable(prop.toOriginal().declaringType, tableType)
    }

    fun getTableTypeForProp(prop: ImmutableProp, type: ImmutableType): ImmutableType? {
        if (strategy != InheritanceType.JOINED) {
            return type
        }
        if (prop.isId || prop.toOriginal().isId) {
            return type
        }
        var tableType: ImmutableType? = type
        while (tableType != null) {
            if (tableType.isEntity && isPropAvailableInTable(prop, tableType)) {
                return tableType
            }
            tableType = tableType.primarySuperType
        }
        return null
    }

    val discriminatorTypeMap: Map<Any?, ImmutableType>
        get() = getDiscriminatorTypeMap(rootType)

    fun getDiscriminatorTypeMap(baseType: ImmutableType): Map<Any?, ImmutableType> {
        val map = LinkedHashMap<Any?, ImmutableType>()
        for (type in getConcreteTypes(baseType)) {
            val value = getDiscriminatorValue(type)
            if (value != null) {
                map[value] = type
            }
        }
        return Collections.unmodifiableMap(map)
    }

    fun getDiscriminatorValue(type: ImmutableType): Any? {
        getDiscriminatorProp(type)
        val value = type.discriminatorValue ?: return null
        return discriminatorValue(value)
    }

    fun discriminatorValue(value: String): Any? {
        val propType = discriminatorProp.returnClass
        if (propType.isEnum) {
            val constants = propType.enumConstants
            if (constants != null) {
                for (constant in constants) {
                    if ((constant as Enum<*>).name == value) {
                        return constant
                    }
                }
            }
            throw IllegalArgumentException("No enum constant ${propType.canonicalName}.$value")
        }
        return value
    }

    override fun toString(): String =
        "InheritanceInfo{rootType=$rootType, strategy=$strategy, " +
            "joinedTableDissociateAction=$joinedTableDissociateAction, " +
            "discriminatorProp=$discriminatorProp}"

    companion object {

        private fun isDeclaringTypeAvailableInTable(
            declaringType: ImmutableType,
            tableType: ImmutableType
        ): Boolean {
            if (declaringType === tableType) {
                return true
            }
            if (!declaringType.isMappedSuperclass || !tableType.allTypes.contains(declaringType)) {
                return false
            }
            val superType = tableType.primarySuperType
            return superType == null || !superType.allTypes.contains(declaringType)
        }
    }
}
