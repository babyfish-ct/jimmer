package org.babyfish.jimmer.sql.fetcher

fun interface RecursionStrategy<E> {

    fun isRecursive(args: Args<E>): Boolean

    class Args<E>(val entity: E, val depth: Int) {

        override fun toString(): String = "Args{entity=$entity, depth=$depth}"
    }
}
