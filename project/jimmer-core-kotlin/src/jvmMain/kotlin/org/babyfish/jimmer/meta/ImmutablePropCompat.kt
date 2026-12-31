package org.babyfish.jimmer.meta

import org.babyfish.jimmer.sql.meta.SqlTemplate

import org.babyfish.jimmer.kt.toImmutableProp

import org.babyfish.jimmer.compat.PlatformClass

actual fun immutablePropReturnClass(prop: ImmutableProp): PlatformClass<*> = prop.returnClass

actual fun immutablePropElementClass(prop: ImmutableProp): PlatformClass<*> = prop.elementClass

actual fun immutablePropIsNullable(prop: ImmutableProp): Boolean = prop.isNullable

actual fun immutablePropIsReferenceList(prop: ImmutableProp, level: TargetLevel): Boolean =
    prop.isReferenceList(level)

actual fun immutablePropIsColumnDefinition(prop: ImmutableProp): Boolean = prop.isColumnDefinition

actual fun immutablePropIsScalarList(prop: ImmutableProp): Boolean = prop.isScalarList

actual fun immutablePropIsScalar(prop: ImmutableProp, level: TargetLevel): Boolean =
    prop.isScalar(level)

actual fun immutablePropIsDiscriminator(prop: ImmutableProp): Boolean = prop.isDiscriminator

actual fun immutablePropOfKProperty(prop: kotlin.reflect.KProperty1<*, *>): ImmutableProp =
    prop.toImmutableProp()

actual fun immutablePropIsTransient(prop: ImmutableProp): Boolean = prop.isTransient

actual fun immutablePropHasTransientResolver(prop: ImmutableProp): Boolean =
    prop.hasTransientResolver()

actual fun immutablePropIsRemote(prop: ImmutableProp): Boolean = prop.isRemote

actual fun immutablePropSqlTemplate(prop: ImmutableProp): SqlTemplate? = prop.sqlTemplate

actual fun immutablePropOpposite(prop: ImmutableProp): ImmutableProp? = prop.opposite

actual fun immutablePropIsReference(prop: ImmutableProp, level: TargetLevel): Boolean =
    prop.isReference(level)

actual fun immutablePropIsLogicalDeleted(prop: ImmutableProp): Boolean =
    prop.isLogicalDeleted

actual fun immutableTypeIdProp(type: ImmutableType): ImmutableProp =
    type.idProp

actual fun immutablePropIsEmbedded(prop: ImmutableProp, level: EmbeddedLevel): Boolean =
    prop.isEmbedded(level)
