package org.babyfish.jimmer.sql.collection

import org.babyfish.jimmer.meta.PropId
import org.babyfish.jimmer.runtime.ImmutableSpi

open class ManyToManyViewList<M, E>(
    private val deeperPropId: PropId,
    private val middleList: List<M>
) : MutableList<E> {

    open override val size: Int
        get() = middleList.size

    open override fun isEmpty(): Boolean = middleList.isEmpty()

    open override fun contains(element: E): Boolean {
        for (middle in middleList) {
            if (toElement(middle)!!.equals(element)) {
                return true
            }
        }
        return false
    }

    open override fun containsAll(elements: Collection<E>): Boolean {
        for (target in elements) {
            if (!contains(target)) {
                return false
            }
        }
        return true
    }

    open override fun indexOf(element: E): Int {
        val itr = (middleList as MutableList<M>).listIterator(0)
        while (itr.hasNext()) {
            if (toElement(itr.next())!!.equals(element)) {
                return itr.nextIndex() - 1
            }
        }
        return -1
    }

    open override fun lastIndexOf(element: E): Int {
        val itr = (middleList as MutableList<M>).listIterator(middleList.size)
        while (itr.hasPrevious()) {
            if (toElement(itr.previous())!!.equals(element)) {
                return itr.previousIndex() + 1
            }
        }
        return -1
    }

    open fun toArray(): Array<Any?> {
        val arr = arrayOfNulls<Any?>(middleList.size)
        var index = 0
        for (middle in middleList) {
            arr[index++] = toElement(middle)
        }
        return arr
    }

    @Suppress("UNCHECKED_CAST")
    open fun <T> toArray(a: Array<T>): Array<T> {
        var array = a
        val size = middleList.size
        if (size > array.size) {
            array = arrayOfNulls<Any?>(size) as Array<T>
        }
        var index = 0
        for (middle in middleList) {
            array[index++] = toElement(middle) as T
        }
        return array
    }

    open override fun get(index: Int): E = toElement(middleList[index])

    open override fun subList(fromIndex: Int, toIndex: Int): MutableList<E> =
        ManyToManyViewList(deeperPropId, middleList.subList(fromIndex, toIndex))

    open override fun iterator(): MutableIterator<E> =
        Itr((middleList as MutableList<M>).listIterator(0))

    open override fun listIterator(): MutableListIterator<E> =
        Itr((middleList as MutableList<M>).listIterator(0))

    open override fun listIterator(index: Int): MutableListIterator<E> =
        Itr((middleList as MutableList<M>).listIterator(index))

    open override fun hashCode(): Int {
        var hashCode = 1
        for (middle in middleList) {
            hashCode = 31 * hashCode + toElement(middle)!!.hashCode()
        }
        return hashCode
    }

    open override fun equals(other: Any?): Boolean {
        if (other === this) {
            return true
        }
        if (other !is List<*>) {
            return false
        }
        if (middleList.size != other.size) {
            return false
        }
        val middleItr = middleList.iterator()
        val otherItr = other.iterator()
        while (middleItr.hasNext() && otherItr.hasNext()) {
            if (!toElement(middleItr.next())!!.equals(otherItr.next())) {
                return false
            }
        }
        return !(middleItr.hasNext() || otherItr.hasNext())
    }

    open override fun toString(): String {
        val itr = middleList.iterator()
        if (!itr.hasNext()) {
            return "[]"
        }
        val sb = StringBuilder()
        sb.append('[')
        while (true) {
            val middle = itr.next()
            sb.append(toElement(middle))
            if (!itr.hasNext()) {
                return sb.append(']').toString()
            }
            sb.append(',').append(' ')
        }
    }

    @Suppress("UNCHECKED_CAST")
    private fun toElement(middle: M): E =
        (middle as ImmutableSpi).__get(deeperPropId) as E

    @Deprecated("Unsupported operation")
    open override fun add(element: E): Boolean {
        throw UnsupportedOperationException("The current list is immutable")
    }

    @Deprecated("Unsupported operation")
    open override fun add(index: Int, element: E) {
        throw UnsupportedOperationException("The current list is immutable")
    }

    @Deprecated("Unsupported operation")
    open override fun addAll(elements: Collection<E>): Boolean {
        throw UnsupportedOperationException("The current list is immutable")
    }

    @Deprecated("Unsupported operation")
    open override fun addAll(index: Int, elements: Collection<E>): Boolean {
        throw UnsupportedOperationException("The current list is immutable")
    }

    @Deprecated("Unsupported operation")
    open override fun clear() {
        throw UnsupportedOperationException("The current list is immutable")
    }

    @Deprecated("Unsupported operation")
    open override fun remove(element: E): Boolean {
        throw UnsupportedOperationException("The current list is immutable")
    }

    @Deprecated("Unsupported operation")
    open override fun removeAt(index: Int): E {
        throw UnsupportedOperationException("The current list is immutable")
    }

    @Deprecated("Unsupported operation")
    open override fun removeAll(elements: Collection<E>): Boolean {
        throw UnsupportedOperationException("The current list is immutable")
    }

    @Deprecated("Unsupported operation")
    open override fun retainAll(elements: Collection<E>): Boolean {
        throw UnsupportedOperationException("The current list is immutable")
    }

    open override fun set(index: Int, element: E): E {
        throw UnsupportedOperationException("The current list is immutable")
    }

    private inner class Itr(
        private val itr: MutableListIterator<M>
    ) : MutableListIterator<E> {

        override fun hasNext(): Boolean = itr.hasNext()

        override fun next(): E = toElement(itr.next())

        override fun hasPrevious(): Boolean = itr.hasPrevious()

        override fun previous(): E = toElement(itr.previous())

        override fun nextIndex(): Int = itr.nextIndex()

        override fun previousIndex(): Int = itr.previousIndex()

        @Deprecated("Unsupported operation")
        override fun remove() {
            throw UnsupportedOperationException("The current list is immutable")
        }

        @Deprecated("Unsupported operation")
        override fun set(element: E) {
            throw UnsupportedOperationException("The current list is immutable")
        }

        @Deprecated("Unsupported operation")
        override fun add(element: E) {
            throw UnsupportedOperationException("The current list is immutable")
        }
    }
}
