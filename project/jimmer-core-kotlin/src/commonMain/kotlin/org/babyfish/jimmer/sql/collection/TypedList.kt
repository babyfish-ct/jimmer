package org.babyfish.jimmer.sql.collection

class TypedList<E> private constructor(
    val sqlElementType: String,
    private val arr: Array<E>?,
    private val from: Int,
    private val to: Int
) : MutableList<E> {

    constructor(sqlElementType: String, arr: Array<E>?) :
        this(sqlElementType, arr, 0, arr?.size ?: 0)

    override val size: Int
        get() = to - from

    override fun isEmpty(): Boolean = to == from

    override fun get(index: Int): E {
        if (index < 0 || index >= size) {
            throw IndexOutOfBoundsException()
        }
        return arr!![from + index]
    }

    override fun contains(element: E): Boolean = indexOf(element) != -1

    override fun containsAll(elements: Collection<E>): Boolean {
        for (o in elements) {
            if (!contains(o)) {
                return false
            }
        }
        return true
    }

    override fun indexOf(element: E): Int {
        for (i in from until to) {
            if (arr!![i] == element) {
                return from + i
            }
        }
        return -1
    }

    override fun lastIndexOf(element: E): Int {
        for (i in to - 1 downTo from) {
            if (arr!![i] == element) {
                return from + i
            }
        }
        return -1
    }

    @Suppress("UNCHECKED_CAST")
    fun toArray(): Array<Any?> {
        val array = arr!!
        return if (from == 0 && to == array.size) {
            array as Array<Any?>
        } else {
            array.copyOfRange(from, to) as Array<Any?>
        }
    }

    fun <T> toArray(a: Array<T>): Array<T> {
        val count = minOf(a.size, to - from)
        for (i in 0 until count) {
            a[i] = arr!![from + i] as T
        }
        return a
    }

    @Deprecated("Unsupported operation")
    override fun add(element: E): Boolean {
        throw UnsupportedOperationException()
    }

    @Deprecated("Unsupported operation")
    override fun remove(element: E): Boolean {
        throw UnsupportedOperationException()
    }

    @Deprecated("Unsupported operation")
    override fun addAll(elements: Collection<E>): Boolean {
        throw UnsupportedOperationException()
    }

    @Deprecated("Unsupported operation")
    override fun addAll(index: Int, elements: Collection<E>): Boolean {
        throw UnsupportedOperationException()
    }

    @Deprecated("Unsupported operation")
    override fun removeAll(elements: Collection<E>): Boolean {
        throw UnsupportedOperationException()
    }

    @Deprecated("Unsupported operation")
    override fun retainAll(elements: Collection<E>): Boolean {
        throw UnsupportedOperationException()
    }

    @Deprecated("Unsupported operation")
    override fun clear() {
        throw UnsupportedOperationException()
    }

    @Deprecated("Unsupported operation")
    override fun set(index: Int, element: E): E {
        throw UnsupportedOperationException()
    }

    @Deprecated("Unsupported operation")
    override fun add(index: Int, element: E) {
        throw UnsupportedOperationException()
    }

    @Deprecated("Unsupported operation")
    override fun removeAt(index: Int): E {
        throw UnsupportedOperationException()
    }

    override fun iterator(): MutableIterator<E> = Itr(from)

    override fun listIterator(): MutableListIterator<E> = Itr(from)

    override fun listIterator(index: Int): MutableListIterator<E> {
        if (index < 0 || index > to - from) {
            throw IndexOutOfBoundsException()
        }
        return Itr(from + index)
    }

    override fun subList(fromIndex: Int, toIndex: Int): MutableList<E> {
        if (fromIndex < 0 || toIndex > to - from) {
            throw IndexOutOfBoundsException()
        }
        if (fromIndex > toIndex) {
            throw IllegalArgumentException("Illegal index range, \"fromIndex\" cannot be greater than \"toIndex\"")
        }
        return TypedList(sqlElementType, arr, from + fromIndex, from + toIndex)
    }

    inner open class Itr internal constructor(
        private var index: Int
    ) : MutableListIterator<E> {

        open override fun hasNext(): Boolean = index < to

        open override fun next(): E {
            if (index >= to) {
                throw NoSuchElementException()
            }
            return arr!![index++]
        }

        open override fun hasPrevious(): Boolean = index > from

        open override fun previous(): E {
            if (index <= from) {
                throw NoSuchElementException()
            }
            return arr!![--index]
        }

        open override fun nextIndex(): Int = index

        open override fun previousIndex(): Int = index - 1

        open override fun remove() {
            throw UnsupportedOperationException()
        }

        open override fun set(element: E) {
            throw UnsupportedOperationException()
        }

        open override fun add(element: E) {
            throw UnsupportedOperationException()
        }
    }

    override fun hashCode(): Int {
        var hashCode = 1
        for (i in from until to) {
            val e = arr!![i]
            hashCode = 31 * hashCode + (e?.hashCode() ?: 0)
        }
        return hashCode
    }

    override fun equals(other: Any?): Boolean {
        if (this === other) {
            return true
        }
        if (other !is List<*>) {
            return false
        }
        if (to - from != other.size) {
            return false
        }
        val itr = other.iterator()
        for (i in from until to) {
            if (arr!![i] != itr.next()) {
                return false
            }
        }
        return true
    }

    override fun toString(): String {
        if (from == to) {
            return "[]"
        }
        val builder = StringBuilder()
        builder.append('[')
        for (i in from until to) {
            val e = arr!![i]
            builder.append(if (e === this) "(this Collection)" else e)
            if (i + 1 < to) {
                builder.append(',').append(' ')
            }
        }
        builder.append(']')
        return builder.toString()
    }
}
