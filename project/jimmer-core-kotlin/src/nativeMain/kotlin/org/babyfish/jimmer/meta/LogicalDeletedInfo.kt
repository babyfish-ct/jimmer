package org.babyfish.jimmer.meta

actual class LogicalDeletedInfo internal constructor(
    val prop: ImmutableProp,
    val isNe: Boolean,
    val isEnum: Boolean,
    val isInt: Boolean,
    val isBoolean: Boolean,
    val initializedValue: Any?
)
