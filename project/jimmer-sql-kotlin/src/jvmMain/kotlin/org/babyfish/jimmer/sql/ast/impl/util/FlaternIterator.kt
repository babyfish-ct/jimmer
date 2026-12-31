package org.babyfish.jimmer.sql.ast.impl.util

import java.util.NoSuchElementException

@JvmSuppressWildcards
open class FlaternIterator<E>(
    private val listItr: Iterator<List<E>>
) : Iterator<E> {

    private var currentItr: Iterator<E>? = null

    init {
        locate()
    }

    override fun hasNext(): Boolean = currentItr != null

    override fun next(): E {
        val curItr = currentItr ?: throw NoSuchElementException()
        val e = curItr.next()
        if (!curItr.hasNext()) {
            locate()
        }
        return e
    }

    private fun locate() {
        while (listItr.hasNext()) {
            val list = listItr.next()
            if (!list.isEmpty()) {
                currentItr = list.iterator()
                return
            }
        }
        currentItr = null
    }
}
