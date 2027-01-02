package org.babyfish.jimmer.sql.kt.fetcher

import kotlin.reflect.KClass

class FetcherCreator<T : Any> internal constructor(val type: KClass<T>) {
    override fun equals(other: Any?): Boolean =
        other is FetcherCreator<*> && other.type == type

    override fun hashCode(): Int = type.hashCode()

    override fun toString(): String = "FetcherCreator($type)"
}

fun <T : Any> newFetcher(type: KClass<T>): FetcherCreator<T> =
    FetcherCreator(type)
