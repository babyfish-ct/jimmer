package org.babyfish.jimmer.sql.ast.impl.mutation

import java.util.ArrayList
import java.util.NoSuchElementException

class EntityList<E> : EntityCollection<E>, MutableCollection<E> {

    private val entities: MutableList<E>

    constructor() {
        entities = ArrayList()
    }

    constructor(size: Int) {
        entities = ArrayList(size)
    }

    override fun isEmpty(): Boolean =
        entities.isEmpty()

    override val size: Int
        get() = entities.size

    override fun contains(element: E): Boolean =
        entities.contains(element)

    @Suppress("UNCHECKED_CAST")
    override fun containsAll(elements: Collection<E>): Boolean =
        (entities as MutableList<Any?>).contains(elements)

    override fun iterator(): MutableIterator<E> =
        entities.iterator()

    override fun add(element: E): Boolean =
        entities.add(element)

    override fun addAll(elements: Collection<E>): Boolean =
        entities.addAll(elements)

    override fun remove(element: E): Boolean {
        throw UnsupportedOperationException()
    }

    override fun removeAll(elements: Collection<E>): Boolean {
        throw UnsupportedOperationException()
    }

    override fun retainAll(elements: Collection<E>): Boolean {
        throw UnsupportedOperationException()
    }

    override fun clear() {
        throw UnsupportedOperationException()
    }

    override fun items(): Iterable<EntityCollection.Item<E>> =
        object : Iterable<EntityCollection.Item<E>> {
            override fun iterator(): Iterator<EntityCollection.Item<E>> =
                ItemItr(entities.iterator())

            override fun toString(): String {
                val builder = StringBuilder()
                builder.append('[')
                var addComma = false
                for (item in this) {
                    if (addComma) {
                        builder.append(", ")
                    } else {
                        addComma = true
                    }
                    builder.append(item)
                }
                builder.append(']')
                return builder.toString()
            }
        }

    private class ItemItr<E>(private val itr: Iterator<E>) : Iterator<EntityCollection.Item<E>> {

        override fun hasNext(): Boolean =
            itr.hasNext()

        override fun next(): EntityCollection.Item<E> =
            ItemImpl(itr.next())
    }

    private class ItemImpl<E>(private val data: E) : EntityCollection.Item<E> {

        override fun getEntity(): E =
            data

        override fun getOriginalEntities(): Iterable<E> =
            object : Iterable<E> {
                override fun iterator(): Iterator<E> =
                    SingleItr(data)
            }

        override fun toString(): String =
            "{entity:" +
                data +
                "}"
    }

    private class SingleItr<E>(private var data: E?) : Iterator<E> {

        override fun hasNext(): Boolean =
            data != null

        override fun next(): E {
            val e = data ?: throw NoSuchElementException()
            data = null
            return e
        }
    }
}
