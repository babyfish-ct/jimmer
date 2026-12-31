package org.babyfish.jimmer.runtime

import java.util.Collections
import java.util.LinkedList

internal object ListUtils {

    private val RA_TYPE: Class<*> = Collections.unmodifiableList(ArrayList<Any?>()).javaClass

    private val NON_RA_TYPE: Class<*> = Collections.unmodifiableList(LinkedList<Any?>()).javaClass

    @JvmStatic
    fun <E> unmodifiable(list: List<@JvmSuppressWildcards E>?): List<E>? {
        if (list == null || list.javaClass == RA_TYPE || list.javaClass == NON_RA_TYPE) {
            return list
        }
        // Java 8 does not reuse existing unmodifiable wrappers.
        return Collections.unmodifiableList(list)
    }
}
