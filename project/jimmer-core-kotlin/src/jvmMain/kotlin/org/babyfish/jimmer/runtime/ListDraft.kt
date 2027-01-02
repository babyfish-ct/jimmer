package org.babyfish.jimmer.runtime

import org.babyfish.jimmer.Draft
import org.babyfish.jimmer.impl.util.Classes
import java.util.ArrayList
import java.util.ConcurrentModificationException
import java.util.NoSuchElementException

actual open class ListDraft<E>(
    private val ctx: DraftContext?,
    elementType: Class<E>,
    private val base: List<@JvmSuppressWildcards E>
) : MutableList<E>, Draft {

    private val elementType: Class<E> =
        Classes.boxTypeOf(elementType) as Class<E>

    private var modified: MutableList<E>? = null

    private var modCount: Int = 0

    constructor(
        elementType: Class<E>,
        base: List<@JvmSuppressWildcards E>
    ) : this(null, elementType, base)

    open fun draftContext(): DraftContext? = ctx

    open fun isBase(list: List<*>?): Boolean = base === list

    override val size: Int
        get() = (modified ?: base).size

    override fun isEmpty(): Boolean = (modified ?: base).isEmpty()

    override fun indexOf(element: E): Int = (modified ?: base).indexOf(element)

    override fun lastIndexOf(element: E): Int = (modified ?: base).lastIndexOf(element)

    override fun get(index: Int): E = output((modified ?: base)[index])

    override fun contains(element: E): Boolean = (modified ?: base).contains(element)

    override fun containsAll(elements: Collection<E>): Boolean = (modified ?: base).containsAll(elements)

    open fun toArray(): Array<Any?> {
        val arr = arrayOfNulls<Any?>(size)
        var index = 0
        for (e in this) {
            arr[index++] = e
        }
        return arr
    }

    @Suppress("UNCHECKED_CAST")
    open fun <T> toArray(a: Array<T>): Array<T> {
        val size = size
        val arr: Array<T> = if (a.size >= size) a else arrayOfNulls<Any?>(size) as Array<T>
        var index = 0
        for (e in this) {
            arr[index++] = e as T
        }
        return arr
    }

    override fun hashCode(): Int = (modified ?: base).hashCode()

    override fun equals(other: Any?): Boolean = (modified ?: base).equals(other)

    override fun toString(): String = (modified ?: base).toString()

    override fun add(element: E): Boolean {
        input(element)
        modCount++
        return mutable().add(element)
    }

    override fun addAll(elements: Collection<E>): Boolean {
        for (element in elements) {
            input(element)
        }
        modCount++
        return mutable().addAll(elements)
    }

    override fun add(index: Int, element: E) {
        input(element)
        modCount++
        mutable().add(index, element)
    }

    override fun addAll(index: Int, elements: Collection<E>): Boolean {
        for (element in elements) {
            input(element)
        }
        modCount++
        return mutable().addAll(index, elements)
    }

    override fun clear() {
        if (!isEmpty()) {
            mutable().clear()
            modCount++
        }
    }

    override fun remove(element: E): Boolean {
        if (mutable().remove(element)) {
            modCount++
            return true
        }
        return false
    }

    override fun removeAll(elements: Collection<E>): Boolean {
        if (mutable().removeAll(elements)) {
            modCount++
            return true
        }
        return false
    }

    override fun retainAll(elements: Collection<E>): Boolean {
        if (mutable().retainAll(elements)) {
            modCount++
            return true
        }
        return false
    }

    override fun set(index: Int, element: E): E {
        modCount++
        return output(mutable().set(index, element))
    }

    override fun removeAt(index: Int): E {
        modCount++
        return output(mutable().removeAt(index))
    }

    override fun iterator(): MutableIterator<E> = listIterator(0)

    override fun listIterator(): MutableListIterator<E> = listIterator(0)

    override fun listIterator(index: Int): MutableListIterator<E> =
        Itr(0, 0, index, true, null)

    override fun subList(fromIndex: Int, toIndex: Int): MutableList<E> {
        val list = modified ?: base
        if (fromIndex < 0 || toIndex > list.size) {
            throw IndexOutOfBoundsException()
        }
        return SubList(fromIndex, list.size - toIndex)
    }

    private fun removeRange(
        headHide: Int,
        tailHide: Int,
        predicate: ((E) -> Boolean)?
    ): Boolean {
        modCount++
        val m = mutable()
        val itr = m
            .subList(headHide, m.size - tailHide)
            .listIterator(m.size - headHide - tailHide)
        var changed = false
        while (itr.hasPrevious()) {
            val element = itr.previous()
            if (predicate == null || predicate(element)) {
                itr.remove()
                changed = true
            }
        }
        return changed
    }

    private fun mutable(): MutableList<E> {
        var m = modified
        if (m == null) {
            m = ArrayList(base)
            modified = m
        }
        return m
    }

    private fun input(element: Any?): E {
        if (element == null || !elementType.isAssignableFrom(element.javaClass)) {
            throw IllegalArgumentException(
                "New element's type must be \"" +
                    elementType.name +
                    "\""
            )
        }
        @Suppress("UNCHECKED_CAST")
        return element as E
    }

    private fun output(element: E): E {
        if (ctx != null) {
            return ctx.toDraftObject(element)
        }
        return element
    }

    open fun resolve(): List<E> {
        resolveElements()

        var b: List<E> = base
        if (b is ListDraft<*>) {
            // A property-local draft can wrap a list assigned from another property or context.
            // Resolve that base through this context so cached getters cannot bypass context validation.
            b = if (ctx != null) ctx.resolveList(b) else (b as ListDraft<E>).resolve()
        }
        val m = modified
        if (m == null) {
            return b
        }
        if (b.size == m.size) {
            val itr1 = b.iterator()
            val itr2 = m.iterator()
            var changed = false
            while (!changed && itr1.hasNext() && itr2.hasNext()) {
                val e1 = itr1.next()
                val e2 = itr2.next()
                if (ctx != null) {
                    changed = e1 is DraftSpi || !ImmutableSpi.equals(e1, e2, true)
                } else {
                    changed = !e1!!.equals(e2)
                }
            }
            if (!changed) {
                return b
            }
        }
        return m
    }

    private fun resolveElements() {
        val ctx = this.ctx
        if (ctx != null) {
            val itr = Itr(0, 0, 0, false, null)
            while (itr.hasNext()) {
                val unresolved = itr.next()
                val resolved = ctx.resolveObject(unresolved)
                if (unresolved !== resolved) {
                    itr.set(resolved)
                }
            }
        }
    }

    private inner class Itr(
        private val headHide: Int,
        private val tailHide: Int,
        index: Int,
        private val outputDraft: Boolean,
        private val modCountChanged: ((Int) -> Unit)?
    ) : MutableListIterator<E> {

        private var absIndex: Int

        private var cursor: Cursor? = null

        private var modCount: Int

        private var baseItr: ListIterator<E>?

        private var modifiedItr: MutableListIterator<E>? = null

        init {
            absIndex = headHide + index
            val parent = this@ListDraft
            modCount = parent.modCount
            baseItr = (parent.modified ?: parent.base).listIterator(absIndex)
        }

        override fun hasNext(): Boolean {
            val parent = this@ListDraft
            if (modCount != parent.modCount) {
                throw ConcurrentModificationException()
            }
            return absIndex < (parent.modified ?: parent.base).size - tailHide
        }

        override fun next(): E {
            val parent = this@ListDraft
            if (modCount != parent.modCount) {
                throw ConcurrentModificationException()
            }
            if (absIndex >= (parent.modified ?: parent.base).size - tailHide) {
                throw NoSuchElementException()
            }
            cursor = Cursor(true, absIndex++)
            val next = (modifiedItr ?: baseItr)!!.next()
            return if (outputDraft) output(next) else next
        }

        override fun nextIndex(): Int {
            if (modCount != this@ListDraft.modCount) {
                throw ConcurrentModificationException()
            }
            return absIndex - headHide
        }

        override fun hasPrevious(): Boolean {
            if (modCount != this@ListDraft.modCount) {
                throw ConcurrentModificationException()
            }
            return absIndex > headHide
        }

        override fun previous(): E {
            if (modCount != this@ListDraft.modCount) {
                throw ConcurrentModificationException()
            }
            if (absIndex <= headHide) {
                throw NoSuchElementException()
            }
            cursor = Cursor(false, --absIndex)
            val previous = (modifiedItr ?: baseItr)!!.previous()
            return if (outputDraft) output(previous) else previous
        }

        override fun previousIndex(): Int {
            if (modCount != this@ListDraft.modCount) {
                throw ConcurrentModificationException()
            }
            return absIndex - headHide - 1
        }

        override fun remove() {
            if (modCount != this@ListDraft.modCount) {
                throw ConcurrentModificationException()
            }
            val c = cursor ?: throw IllegalStateException()
            val pos = c.pos
            mutableItr().remove()
            if (pos < absIndex) {
                absIndex--
            }
            cursor = null
            modCount = this@ListDraft.modCount
            modCountChanged?.invoke(modCount)
        }

        override fun add(element: E) {
            if (modCount != this@ListDraft.modCount) {
                throw ConcurrentModificationException()
            }
            mutableItr().add(input(element))
            absIndex++
            cursor = null
            modCount = this@ListDraft.modCount
            modCountChanged?.invoke(modCount)
        }

        override fun set(element: E) {
            if (modCount != this@ListDraft.modCount) {
                throw ConcurrentModificationException()
            }
            if (cursor == null) {
                throw IllegalStateException()
            }
            mutableItr().set(input(element))
            modCount = this@ListDraft.modCount
            modCountChanged?.invoke(modCount)
        }

        private fun mutableItr(): MutableListIterator<E> {
            val existing = modifiedItr
            if (existing != null) {
                return existing
            }
            val c = cursor
            if (c == null) {
                return this@ListDraft.mutable().listIterator(absIndex)
            }
            val itr = c.recreate(this@ListDraft.mutable())
            modifiedItr = itr
            baseItr = null
            return itr
        }
    }

    private inner class SubList(
        private val headHide: Int,
        private val tailHide: Int
    ) : MutableList<E> {

        private var modCount: Int = this@ListDraft.modCount

        override fun isEmpty(): Boolean {
            if (modCount != this@ListDraft.modCount) {
                throw ConcurrentModificationException()
            }
            return this@ListDraft.size <= headHide + tailHide
        }

        override val size: Int
            get() {
                if (modCount != this@ListDraft.modCount) {
                    throw ConcurrentModificationException()
                }
                return this@ListDraft.size - headHide - tailHide
            }

        override fun contains(element: E): Boolean {
            if (modCount != this@ListDraft.modCount) {
                throw ConcurrentModificationException()
            }
            val absIndex = this@ListDraft.indexOf(element)
            return absIndex >= headHide && absIndex < this@ListDraft.size - tailHide
        }

        override fun containsAll(elements: Collection<E>): Boolean {
            if (modCount != this@ListDraft.modCount) {
                throw ConcurrentModificationException()
            }
            for (element in elements) {
                val absIndex = this@ListDraft.indexOf(element)
                if (absIndex < headHide || absIndex >= this@ListDraft.size - tailHide) {
                    return false
                }
            }
            return true
        }

        override fun get(index: Int): E {
            val parent = this@ListDraft
            if (modCount != parent.modCount) {
                throw ConcurrentModificationException()
            }
            if (index < 0 || index >= parent.size - headHide - tailHide) {
                throw IndexOutOfBoundsException()
            }
            return parent[headHide + index]
        }

        override fun indexOf(element: E): Int {
            val parent = this@ListDraft
            if (modCount != parent.modCount) {
                throw ConcurrentModificationException()
            }
            val absIndex = parent.indexOf(element)
            if (absIndex >= headHide && absIndex < parent.size - tailHide) {
                return absIndex - headHide
            }
            return -1
        }

        override fun lastIndexOf(element: E): Int {
            val parent = this@ListDraft
            if (modCount != parent.modCount) {
                throw ConcurrentModificationException()
            }
            val absIndex = parent.lastIndexOf(element)
            if (absIndex >= headHide && absIndex < parent.size - tailHide) {
                return absIndex - headHide
            }
            return -1
        }

        fun toArray(): Array<Any?> {
            val parent = this@ListDraft
            if (modCount != parent.modCount) {
                throw ConcurrentModificationException()
            }
            val arr = arrayOfNulls<Any?>(size)
            var index = 0
            for (e in this) {
                arr[index++] = e
            }
            return arr
        }

        @Suppress("UNCHECKED_CAST")
        fun <T> toArray(a: Array<T>): Array<T> {
            val parent = this@ListDraft
            if (modCount != parent.modCount) {
                throw ConcurrentModificationException()
            }
            val size = size
            val arr: Array<T> = if (a.size >= size) a else arrayOfNulls<Any?>(size) as Array<T>
            var index = 0
            for (e in this) {
                arr[index++] = e as T
            }
            return arr
        }

        override fun hashCode(): Int {
            val parent = this@ListDraft
            if (modCount != parent.modCount) {
                throw ConcurrentModificationException()
            }
            var hashCode = 1
            for (e in this) {
                hashCode = 31 * hashCode + (e?.hashCode() ?: 0)
            }
            return hashCode
        }

        override fun equals(other: Any?): Boolean {
            if (other !is List<*>) {
                return false
            }
            val size = size
            if (size != other.size) {
                return false
            }
            if (size == 0) {
                return true
            }
            val itr = iterator()
            val otherItr = other.iterator()
            while (itr.hasNext()) {
                if (itr.next() != otherItr.next()) {
                    return false
                }
            }
            return false
        }

        override fun toString(): String {
            val itr = iterator()
            if (!itr.hasNext()) {
                return "[]"
            }
            val builder = StringBuilder()
            builder.append('[')
            while (true) {
                val e = itr.next()
                builder.append(e) // No reference cycle here
                if (!itr.hasNext()) {
                    return builder.append(']').toString()
                }
                builder.append(',').append(' ')
            }
        }

        override fun add(element: E): Boolean {
            val parent = this@ListDraft
            if (modCount != parent.modCount) {
                throw ConcurrentModificationException()
            }
            parent.add(parent.size - tailHide, element)
            modCount = parent.modCount
            return true
        }

        override fun add(index: Int, element: E) {
            val parent = this@ListDraft
            if (modCount != parent.modCount) {
                throw ConcurrentModificationException()
            }
            if (index < 0 || index >= parent.size - headHide - tailHide) {
                throw IndexOutOfBoundsException()
            }
            parent.add(index + headHide, element)
            modCount = parent.modCount
        }

        override fun addAll(elements: Collection<E>): Boolean {
            val parent = this@ListDraft
            if (modCount != parent.modCount) {
                throw ConcurrentModificationException()
            }
            if (parent.addAll(parent.size - tailHide, elements)) {
                modCount = parent.modCount
                return true
            }
            return false
        }

        override fun addAll(index: Int, elements: Collection<E>): Boolean {
            val parent = this@ListDraft
            if (modCount != parent.modCount) {
                throw ConcurrentModificationException()
            }
            if (index < 0 || index >= parent.size - headHide - tailHide) {
                throw IndexOutOfBoundsException()
            }
            if (parent.addAll(index + headHide, elements)) {
                modCount = parent.modCount
                return true
            }
            return false
        }

        override fun clear() {
            val parent = this@ListDraft
            if (modCount != parent.modCount) {
                throw ConcurrentModificationException()
            }
            parent.removeRange(headHide, tailHide, null)
            modCount = parent.modCount
        }

        override fun remove(element: E): Boolean {
            val parent = this@ListDraft
            if (modCount != parent.modCount) {
                throw ConcurrentModificationException()
            }
            if (parent.removeRange(headHide, tailHide) { it == element }) {
                modCount = parent.modCount
                return true
            }
            return false
        }

        override fun removeAt(index: Int): E {
            val parent = this@ListDraft
            if (modCount != parent.modCount) {
                throw ConcurrentModificationException()
            }
            if (index < 0 || index >= parent.size - headHide - tailHide) {
                throw IndexOutOfBoundsException()
            }
            val result = parent.removeAt(index + headHide)
            modCount = parent.modCount
            return output(result)
        }

        override fun removeAll(elements: Collection<E>): Boolean {
            val parent = this@ListDraft
            if (modCount != parent.modCount) {
                throw ConcurrentModificationException()
            }
            if (parent.removeRange(headHide, tailHide) { it -> elements.contains(it) }) {
                modCount = parent.modCount
                return true
            }
            return false
        }

        override fun retainAll(elements: Collection<E>): Boolean {
            val parent = this@ListDraft
            if (modCount != parent.modCount) {
                throw ConcurrentModificationException()
            }
            if (parent.removeRange(headHide, tailHide) { it -> !elements.contains(it) }) {
                modCount = parent.modCount
                return true
            }
            return false
        }

        override fun set(index: Int, element: E): E {
            val parent = this@ListDraft
            if (index < 0 || index >= parent.size - headHide - tailHide) {
                throw IndexOutOfBoundsException()
            }
            val result = parent.set(index + headHide, element)
            modCount = parent.modCount
            return output(result)
        }

        override fun iterator(): MutableIterator<E> = listIterator(0)

        override fun listIterator(): MutableListIterator<E> = listIterator(0)

        override fun listIterator(index: Int): MutableListIterator<E> {
            if (modCount != this@ListDraft.modCount) {
                throw ConcurrentModificationException()
            }
            return Itr(headHide, tailHide, index, true) { modCount = it }
        }

        override fun subList(fromIndex: Int, toIndex: Int): MutableList<E> {
            val parent = this@ListDraft
            val size = parent.size - headHide - tailHide
            if (fromIndex > toIndex) {
                throw IllegalArgumentException()
            }
            if (fromIndex < 0 || toIndex > size) {
                throw IndexOutOfBoundsException()
            }
            return SubList(
                headHide + fromIndex,
                tailHide + size - toIndex
            )
        }
    }

    private class Cursor(
        var next: Boolean,
        var pos: Int
    ) {

        fun <E> recreate(list: MutableList<E>): MutableListIterator<E> {
            return if (next) {
                val itr = list.listIterator(pos)
                itr.next()
                itr
            } else {
                val itr = list.listIterator(pos + 1)
                itr.previous()
                itr
            }
        }
    }
}
