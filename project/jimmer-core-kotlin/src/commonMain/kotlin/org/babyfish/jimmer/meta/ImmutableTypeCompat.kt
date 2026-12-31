package org.babyfish.jimmer.meta

import org.babyfish.jimmer.compat.PlatformClass

expect fun immutableTypeJavaClassName(type: ImmutableType): String

expect fun immutableTypeJClass(type: ImmutableType): PlatformClass<*>

expect fun immutableTypeByJClass(type: PlatformClass<*>): ImmutableType

expect fun immutableTypeSimpleName(type: ImmutableType): String

expect fun immutableTypeDiscriminatorValue(type: ImmutableType): Any?

expect fun immutableObjectGetDiscriminator(value: Any): Any?

expect fun immutableTypeLogicalDeletedInfo(type: ImmutableType): LogicalDeletedInfo?

expect fun immutablePropToOriginal(prop: ImmutableProp): ImmutableProp

expect fun logicalDeletedInfoProp(info: LogicalDeletedInfo): ImmutableProp

expect fun logicalDeletedInfoIsNe(info: LogicalDeletedInfo): Boolean

expect fun logicalDeletedInfoTypeIsEnum(info: LogicalDeletedInfo): Boolean

expect fun logicalDeletedInfoTypeIsInt(info: LogicalDeletedInfo): Boolean

expect fun logicalDeletedInfoTypeIsBoolean(info: LogicalDeletedInfo): Boolean

expect fun logicalDeletedInfoAllocateInitializedValue(info: LogicalDeletedInfo): Any?

expect fun immutableTypeKClass(type: ImmutableType): kotlin.reflect.KClass<*>

expect fun immutableTypeByKClass(type: kotlin.reflect.KClass<*>): ImmutableType
