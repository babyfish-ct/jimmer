package org.babyfish.jimmer.sql.ast.impl

internal class TupleProjectionCollection(
    private val tuples: Collection<TupleImplementor>,
    private val index: Int
) : Collection<Any?> {

    override val size: Int
        get() = tuples.size

    override fun isEmpty(): Boolean = tuples.isEmpty()

    override fun contains(element: Any?): Boolean =
        tuples.any { it[index] == element }

    override fun containsAll(elements: Collection<Any?>): Boolean =
        elements.all { contains(it) }

    override fun iterator(): Iterator<Any?> =
        Itr(tuples.iterator(), index)

    private class Itr(
        private val baseItr: Iterator<TupleImplementor>,
        private val index: Int
    ) : Iterator<Any?> {

        override fun hasNext(): Boolean =
            baseItr.hasNext()

        override fun next(): Any? =
            baseItr.next()[index]
    }
}
