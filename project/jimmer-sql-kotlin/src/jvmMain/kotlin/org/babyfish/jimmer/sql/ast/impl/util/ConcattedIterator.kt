package org.babyfish.jimmer.sql.ast.impl.util

import java.util.NoSuchElementException

class ConcattedIterator<E> private constructor(
    private val iterators: Array<out Iterator<E>>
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
        for (itr in iterators) {
            if (itr.hasNext()) {
                currentItr = itr
                return
            }
        }
        currentItr = null
    }

    companion object {

        @JvmStatic
        @SafeVarargs
        fun <E> of(vararg iterators: Iterator<E>): Iterator<E> =
            ConcattedIterator(iterators)
    }
}
