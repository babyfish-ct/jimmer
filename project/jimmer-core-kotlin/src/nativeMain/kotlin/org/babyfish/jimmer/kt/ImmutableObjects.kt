package org.babyfish.jimmer.kt

import org.babyfish.jimmer.ImmutableObjects
import org.babyfish.jimmer.json.JsonCodec
import org.babyfish.jimmer.meta.ImmutableProp
import org.babyfish.jimmer.meta.ImmutableType
import org.babyfish.jimmer.runtime.ImmutableSpi
import kotlin.reflect.KClass
import kotlin.reflect.KProperty1

fun <T : Any> isLoaded(obj: T, prop: KProperty1<T, *>): Boolean =
    ImmutableObjects.isLoaded(obj, prop.name)

fun <T : Any> isLonely(obj: T): Boolean =
    ImmutableObjects.isLonely(obj)

fun getDiscriminator(obj: Any): Any? =
    ImmutableObjects.getDiscriminator(obj)

@Suppress("UNCHECKED_CAST")
fun <T : Any, X> get(obj: T, prop: KProperty1<T, X>): X =
    ImmutableObjects.get(obj, prop.name) as X

inline fun <reified T : Any> makeNullableIdOnly(id: Any?): T? =
    ImmutableObjects.makeIdOnly(ImmutableType.get(T::class), id)

fun <T : Any> makeNullableIdOnly(type: KClass<T>, id: Any?): T? =
    ImmutableObjects.makeIdOnly(ImmutableType.get(type), id)

inline fun <reified T : Any> makeIdOnly(id: Any): T =
    ImmutableObjects.makeIdOnly(ImmutableType.get(T::class), id) ?: error("Internal bug")

fun <T : Any> makeIdOnly(type: KClass<T>, id: Any): T =
    ImmutableObjects.makeIdOnly(ImmutableType.get(type), id) ?: error("Internal bug")

fun <T : Any> toIdOnly(obj: T): T =
    ImmutableObjects.toIdOnly(obj)

fun <T : Any> toLonely(obj: T): T =
    ImmutableObjects.toLonely(obj)

fun <T : Any> deepClone(obj: T): T =
    ImmutableObjects.deepClone(obj)

fun <T : Any> merge(vararg parts: T?): T =
    ImmutableObjects.merge(*parts)!!

fun KProperty1<*, *>.toImmutableProp(): ImmutableProp =
    org.babyfish.jimmer.meta.immutablePropOfKProperty(this)

inline fun <reified I : Any> fromString(json: String): I =
    ImmutableObjects.fromString(I::class, json)

inline fun <reified I : Any> fromString(json: String, jsonCodec: JsonCodec): I =
    ImmutableObjects.fromString(I::class, json, jsonCodec)

fun <I : Any> fromString(type: KClass<I>, json: String): I =
    ImmutableObjects.fromString(type, json)

fun <I : Any> fromString(type: KClass<I>, json: String, jsonCodec: JsonCodec): I =
    ImmutableObjects.fromString(type, json, jsonCodec)
