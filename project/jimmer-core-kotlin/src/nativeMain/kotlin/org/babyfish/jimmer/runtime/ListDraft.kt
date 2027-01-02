package org.babyfish.jimmer.runtime

import org.babyfish.jimmer.Draft
import kotlin.reflect.KClass

actual open class ListDraft<E>(
    private val ctx: DraftContext?,
    private val elementType: KClass<*>,
    private val base: List<E>
) : MutableList<E>, Draft {

    private var modified: MutableList<E>? = null
    private val delegate: List<E> get() = modified ?: base

    open fun draftContext(): DraftContext? = ctx
    open fun isBase(list: List<*>?): Boolean = base === list

    @Suppress("UNCHECKED_CAST")
    open fun resolve(): List<E> =
        (modified ?: base).map { item ->
            if (ctx != null) ctx.resolveObject(item) else item
        } as List<E>

    private fun mutable(): MutableList<E> = modified ?: base.toMutableList().also { modified = it }

    override val size: Int get() = delegate.size
    override fun isEmpty(): Boolean = delegate.isEmpty()
    override fun contains(element: E): Boolean = delegate.contains(element)
    override fun containsAll(elements: Collection<E>): Boolean = delegate.containsAll(elements)
    override fun get(index: Int): E = output(delegate[index])
    override fun indexOf(element: E): Int = delegate.indexOf(element)
    override fun lastIndexOf(element: E): Int = delegate.lastIndexOf(element)
    @Suppress("UNCHECKED_CAST")
    private fun output(value: E): E {
        if (ctx != null && value !is Draft) {
            return ctx.toDraftObject<Any>(value) as E
        }
        return value
    }

    override fun iterator(): MutableIterator<E> = object : MutableIterator<E> {
        private var index = 0
        private var last = -1
        override fun hasNext(): Boolean = index < size
        override fun next(): E {
            if (index >= size) throw NoSuchElementException()
            last = index
            return output(delegate[index++])
        }
        override fun remove() {
            if (last < 0) throw IllegalStateException()
            mutable().removeAt(last)
            index = last
            last = -1
        }
    }

    override fun listIterator(): MutableListIterator<E> = listIterator(0)
    override fun listIterator(index: Int): MutableListIterator<E> = object : MutableListIterator<E> {
        private var cursor = index
        private var last = -1
        override fun hasNext(): Boolean = cursor < size
        override fun next(): E {
            if (cursor >= size) throw NoSuchElementException()
            last = cursor
            return output(delegate[cursor++])
        }
        override fun hasPrevious(): Boolean = cursor > 0
        override fun previous(): E {
            if (cursor <= 0) throw NoSuchElementException()
            last = --cursor
            return output(delegate[cursor])
        }
        override fun nextIndex(): Int = cursor
        override fun previousIndex(): Int = cursor - 1
        override fun remove() {
            if (last < 0) throw IllegalStateException()
            mutable().removeAt(last)
            if (last < cursor) cursor--
            last = -1
        }
        override fun set(element: E) {
            if (last < 0) throw IllegalStateException()
            mutable()[last] = element
        }
        override fun add(element: E) {
            mutable().add(cursor++, element)
            last = -1
        }
    }
    override fun subList(fromIndex: Int, toIndex: Int): MutableList<E> = mutable().subList(fromIndex, toIndex)
    override fun add(element: E): Boolean = mutable().add(element)
    override fun add(index: Int, element: E) { mutable().add(index, element) }
    override fun addAll(elements: Collection<E>): Boolean = mutable().addAll(elements)
    override fun addAll(index: Int, elements: Collection<E>): Boolean = mutable().addAll(index, elements)
    override fun clear() { modified = mutableListOf() }
    override fun remove(element: E): Boolean = if (modified == null) false else modified!!.remove(element)
    override fun removeAt(index: Int): E = mutable().removeAt(index)
    override fun removeAll(elements: Collection<E>): Boolean = mutable().removeAll(elements)
    override fun retainAll(elements: Collection<E>): Boolean = mutable().retainAll(elements)
    override fun set(index: Int, element: E): E = mutable().set(index, element)
    override fun toString(): String = delegate.toString()
}
