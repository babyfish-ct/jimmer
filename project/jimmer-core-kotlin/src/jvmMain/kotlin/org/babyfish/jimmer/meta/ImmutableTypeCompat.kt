package org.babyfish.jimmer.meta

import org.babyfish.jimmer.compat.PlatformClass

actual fun immutableTypeJavaClassName(type: ImmutableType): String = type.javaClass.name

actual fun immutableTypeJClass(type: ImmutableType): PlatformClass<*> = type.javaClass

actual fun immutableTypeByJClass(type: PlatformClass<*>): ImmutableType = ImmutableType.get(type)

actual fun immutableTypeSimpleName(type: ImmutableType): String = type.javaClass.simpleName

actual fun immutableTypeDiscriminatorValue(type: ImmutableType): Any? = type.discriminatorValue

actual fun immutableObjectGetDiscriminator(value: Any): Any? =
    org.babyfish.jimmer.ImmutableObjects.getDiscriminator(value)

actual fun immutableTypeLogicalDeletedInfo(type: ImmutableType): LogicalDeletedInfo? =
    type.logicalDeletedInfo

actual fun immutablePropToOriginal(prop: ImmutableProp): ImmutableProp =
    prop.toOriginal()

actual fun logicalDeletedInfoProp(info: LogicalDeletedInfo): ImmutableProp =
    info.prop

actual fun logicalDeletedInfoIsNe(info: LogicalDeletedInfo): Boolean =
    info.action is LogicalDeletedInfo.Action.Ne

actual fun logicalDeletedInfoTypeIsEnum(info: LogicalDeletedInfo): Boolean =
    info.type.isEnum

actual fun logicalDeletedInfoTypeIsInt(info: LogicalDeletedInfo): Boolean =
    info.type == Int::class.javaPrimitiveType

actual fun logicalDeletedInfoTypeIsBoolean(info: LogicalDeletedInfo): Boolean =
    info.type == Boolean::class.javaPrimitiveType

actual fun logicalDeletedInfoAllocateInitializedValue(info: LogicalDeletedInfo): Any? =
    info.allocateInitializedValue()

actual fun immutableTypeKClass(type: ImmutableType): kotlin.reflect.KClass<*> =
    type.javaClass.kotlin

actual fun immutableTypeByKClass(type: kotlin.reflect.KClass<*>): ImmutableType =
    ImmutableType.get(type.java)
