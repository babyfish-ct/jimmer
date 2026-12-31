package org.babyfish.jimmer.impl.util

import kotlin.jvm.JvmStatic
import org.babyfish.jimmer.compat.PlatformFunction

object CollectionUtils {

    @JvmStatic
    fun <T> toListOrNull(array: Array<T>?): List<T>? =
        array?.asList()

    @Suppress("UNCHECKED_CAST")
    @JvmStatic
    fun <E> first(i: Iterable<E>): E =
        if (i is List<*>) {
            (i as List<E>)[0]
        } else {
            i.iterator().next()
        }

    @JvmStatic
    fun <E, T> map(i: Iterable<E>, mapper: PlatformFunction<E, T>): List<T> {
        val list = if (i is Collection<*>) ArrayList<T>(i.size) else ArrayList()
        for (e in i) {
            if (e != null) {
                list.add(mapper.apply(e))
            }
        }
        return list
    }
}
