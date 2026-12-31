package org.babyfish.jimmer.meta

import org.babyfish.jimmer.compat.PlatformClass
import org.babyfish.jimmer.compat.platformClassOf

actual fun immutableTypeJavaClassName(type: ImmutableType): String =
    type.kotlinClass.qualifiedName ?: type.kotlinClass.simpleName ?: ""

actual fun immutableTypeJClass(type: ImmutableType): PlatformClass<*> = platformClassOf(type.kotlinClass)

actual fun immutableTypeByJClass(type: PlatformClass<*>): ImmutableType {
    val kClass = type.kClass
        ?: throw IllegalArgumentException("The class \"${type.getName()}\" is not a Kotlin class")
    return ImmutableType.get(kClass)
}

actual fun immutableTypeSimpleName(type: ImmutableType): String =
    type.kotlinClass.simpleName ?: ""

actual fun immutableTypeDiscriminatorValue(type: ImmutableType): Any? = null

actual fun immutableObjectGetDiscriminator(value: Any): Any? =
    org.babyfish.jimmer.ImmutableObjects.getDiscriminator(value)

actual fun immutableTypeLogicalDeletedInfo(type: ImmutableType): LogicalDeletedInfo? {
    val prop = type.logicalDeletedProp ?: return null
    val name = prop.elementClass.simpleName
    val initial: Any? = when (name) {
        "Long" -> 0L
        "Int" -> 0
        "Boolean" -> false
        "Short" -> 0.toShort()
        else -> prop.enumValues?.firstOrNull()
    }
    return LogicalDeletedInfo(
        prop,
        isNe = name == "Boolean",
        isEnum = prop.enumValues != null,
        isInt = name == "Int",
        isBoolean = name == "Boolean",
        initializedValue = initial
    )
}

actual fun immutablePropToOriginal(prop: ImmutableProp): ImmutableProp = prop

actual fun logicalDeletedInfoProp(info: LogicalDeletedInfo): ImmutableProp =
    info.prop

actual fun logicalDeletedInfoIsNe(info: LogicalDeletedInfo): Boolean =
    info.isNe

actual fun logicalDeletedInfoTypeIsEnum(info: LogicalDeletedInfo): Boolean =
    info.isEnum

actual fun logicalDeletedInfoTypeIsInt(info: LogicalDeletedInfo): Boolean =
    info.isInt

actual fun logicalDeletedInfoTypeIsBoolean(info: LogicalDeletedInfo): Boolean =
    info.isBoolean

actual fun logicalDeletedInfoAllocateInitializedValue(info: LogicalDeletedInfo): Any? =
    info.initializedValue

actual fun immutableTypeKClass(type: ImmutableType): kotlin.reflect.KClass<*> =
    type.kotlinClass

actual fun immutableTypeByKClass(type: kotlin.reflect.KClass<*>): ImmutableType =
    ImmutableType.get(type)
