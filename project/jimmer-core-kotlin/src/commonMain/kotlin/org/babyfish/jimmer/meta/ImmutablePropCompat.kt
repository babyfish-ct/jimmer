package org.babyfish.jimmer.meta

import org.babyfish.jimmer.sql.meta.SqlTemplate

import org.babyfish.jimmer.compat.PlatformClass

expect fun immutablePropReturnClass(prop: ImmutableProp): PlatformClass<*>

expect fun immutablePropElementClass(prop: ImmutableProp): PlatformClass<*>

expect fun immutablePropIsNullable(prop: ImmutableProp): Boolean

expect fun immutablePropIsReferenceList(prop: ImmutableProp, level: TargetLevel): Boolean

expect fun immutablePropIsColumnDefinition(prop: ImmutableProp): Boolean

expect fun immutablePropIsScalarList(prop: ImmutableProp): Boolean

expect fun immutablePropIsScalar(prop: ImmutableProp, level: TargetLevel): Boolean

expect fun immutablePropIsDiscriminator(prop: ImmutableProp): Boolean

expect fun immutablePropOfKProperty(prop: kotlin.reflect.KProperty1<*, *>): ImmutableProp

expect fun immutablePropIsTransient(prop: ImmutableProp): Boolean

expect fun immutablePropHasTransientResolver(prop: ImmutableProp): Boolean

expect fun immutablePropIsRemote(prop: ImmutableProp): Boolean

expect fun immutablePropSqlTemplate(prop: ImmutableProp): SqlTemplate?

expect fun immutablePropOpposite(prop: ImmutableProp): ImmutableProp?

expect fun immutablePropIsReference(prop: ImmutableProp, level: TargetLevel): Boolean

expect fun immutablePropIsLogicalDeleted(prop: ImmutableProp): Boolean

expect fun immutableTypeIdProp(type: ImmutableType): ImmutableProp

expect fun immutablePropIsEmbedded(prop: ImmutableProp, level: EmbeddedLevel): Boolean
