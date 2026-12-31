package org.babyfish.jimmer.sql.kt.event

import org.babyfish.jimmer.lang.Ref
import org.babyfish.jimmer.sql.compat.immutablePropOf
import org.babyfish.jimmer.sql.event.ChangedRef
import org.babyfish.jimmer.sql.event.DatabaseEvent
import org.babyfish.jimmer.sql.event.EntityEvent
import kotlin.reflect.KProperty1

fun DatabaseEvent.isChanged(prop: KProperty1<*, *>): Boolean =
    isChanged(immutablePropOf(prop))

fun <R> EntityEvent<*>.getUnchangedRef(prop: KProperty1<*, R>): Ref<R>? =
    getUnchangedRef(immutablePropOf(prop))

fun <R> EntityEvent<*>.getChangedRef(prop: KProperty1<*, R>): ChangedRef<R> ?=
    getChangedRef(immutablePropOf(prop))

fun <R> EntityEvent<*>.getUnchangedValue(prop: KProperty1<*, R>): R =
    getUnchangedValue(immutablePropOf(prop))