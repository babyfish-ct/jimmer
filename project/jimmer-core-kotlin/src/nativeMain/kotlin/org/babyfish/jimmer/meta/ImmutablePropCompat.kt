package org.babyfish.jimmer.meta

import org.babyfish.jimmer.sql.meta.SqlTemplate

import kotlin.reflect.KProperty1

import org.babyfish.jimmer.compat.PlatformClass
import org.babyfish.jimmer.compat.platformClassOf

actual fun immutablePropReturnClass(prop: ImmutableProp): PlatformClass<*> = platformClassOf(prop.elementClass)

actual fun immutablePropElementClass(prop: ImmutableProp): PlatformClass<*> = platformClassOf(prop.elementClass)

actual fun immutablePropIsNullable(prop: ImmutableProp): Boolean = prop.isNullable

actual fun immutablePropIsReferenceList(prop: ImmutableProp, level: TargetLevel): Boolean =
    prop.isReferenceList(level)

actual fun immutablePropIsColumnDefinition(prop: ImmutableProp): Boolean =
    !prop.isFormula &&
        !prop.isTransient &&
        (prop.category == ImmutablePropCategory.SCALAR ||
            prop.category == ImmutablePropCategory.SCALAR_LIST ||
            prop.category == ImmutablePropCategory.REFERENCE)

actual fun immutablePropIsScalarList(prop: ImmutableProp): Boolean =
    prop.category == ImmutablePropCategory.SCALAR_LIST

actual fun immutablePropIsScalar(prop: ImmutableProp, level: TargetLevel): Boolean =
    prop.category == ImmutablePropCategory.SCALAR ||
        prop.category == ImmutablePropCategory.SCALAR_LIST

actual fun immutablePropIsDiscriminator(prop: ImmutableProp): Boolean = false

actual fun immutablePropOfKProperty(prop: KProperty1<*, *>): ImmutableProp =
    ImmutableType.tryGetPropReference(prop)
        ?: ImmutableType.tryGetPropByName(prop.name)
        ?: error("Cannot resolve immutable property \"${prop.name}\" on native")

actual fun immutablePropIsTransient(prop: ImmutableProp): Boolean = prop.isTransient

actual fun immutablePropHasTransientResolver(prop: ImmutableProp): Boolean =
    prop.hasTransientResolver()

actual fun immutablePropIsRemote(prop: ImmutableProp): Boolean {
    if (prop.category != org.babyfish.jimmer.meta.ImmutablePropCategory.REFERENCE &&
        prop.category != org.babyfish.jimmer.meta.ImmutablePropCategory.REFERENCE_LIST
    ) {
        return false
    }
    val targetName = prop.targetType.microServiceName ?: return false
    return targetName != prop.declaringType.microServiceName
}

actual fun immutablePropSqlTemplate(prop: ImmutableProp): SqlTemplate? {
    if (!prop.isFormula) return null
    val sql = prop.formulaSql ?: return null
    return runCatching { org.babyfish.jimmer.sql.meta.FormulaTemplate.of(sql) }.getOrNull()
}

actual fun immutablePropOpposite(prop: ImmutableProp): ImmutableProp? = null

actual fun immutablePropIsReference(prop: ImmutableProp, level: TargetLevel): Boolean =
    prop.category == ImmutablePropCategory.REFERENCE && level == TargetLevel.PERSISTENT

actual fun immutablePropIsLogicalDeleted(prop: ImmutableProp): Boolean = prop.isLogicalDeleted

actual fun immutableTypeIdProp(type: ImmutableType): ImmutableProp =
    type.props.values.firstOrNull { it.isId }
        ?: throw IllegalStateException("No id property in $type")

actual fun immutablePropIsEmbedded(prop: ImmutableProp, level: EmbeddedLevel): Boolean =
    prop.isEmbedded(level)
