package org.babyfish.jimmer.sql.ast.impl

import java.util.AbstractCollection

internal class TupleProjectionCollection(
    private val tuples: Collection<TupleImplementor>,
    private val index: Int
) : AbstractCollection<Any?>() {

    override val size: Int
        get() = tuples.size

    override fun clear() {
        throw UnsupportedOperationException()
    }

    override fun add(element: Any?): Boolean {
        throw UnsupportedOperationException()
    }

    override fun addAll(elements: Collection<Any?>): Boolean {
        throw UnsupportedOperationException()
    }

    override fun remove(element: Any?): Boolean {
        throw UnsupportedOperationException()
    }

    override fun removeAll(elements: Collection<Any?>): Boolean {
        throw UnsupportedOperationException()
    }

    override fun retainAll(elements: Collection<Any?>): Boolean {
        throw UnsupportedOperationException()
    }

    override fun iterator(): MutableIterator<Any?> =
        Itr(tuples.iterator(), index)

    private class Itr(
        private val baseItr: Iterator<TupleImplementor>,
        private val index: Int
    ) : MutableIterator<Any?> {

        override fun hasNext(): Boolean =
            baseItr.hasNext()

        override fun next(): Any? =
            baseItr.next().get(index)

        override fun remove() {
            throw UnsupportedOperationException()
        }
    }
}
