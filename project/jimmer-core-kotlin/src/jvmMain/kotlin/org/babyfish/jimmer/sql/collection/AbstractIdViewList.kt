package org.babyfish.jimmer.sql.collection

import org.babyfish.jimmer.meta.ImmutableType
import org.babyfish.jimmer.meta.PropId
import org.babyfish.jimmer.runtime.ImmutableSpi

abstract class AbstractIdViewList<E, ID>(
    @JvmField internal val entityType: ImmutableType,
    @JvmField internal val entityList: List<@JvmSuppressWildcards E>
) : MutableList<ID> {

    @JvmField
    internal val idPropId: PropId = entityType.idProp!!.id

    open override val size: Int
        get() = entityList.size

    open override fun isEmpty(): Boolean = entityList.isEmpty()

    open override fun contains(element: ID): Boolean {
        for (entity in entityList) {
            if (toId(entity)!!.equals(element)) {
                return true
            }
        }
        return false
    }

    open override fun containsAll(elements: Collection<ID>): Boolean {
        for (target in elements) {
            if (!contains(target)) {
                return false
            }
        }
        return true
    }

    open override fun indexOf(element: ID): Int {
        val itr = (entityList as MutableList<E>).listIterator(0)
        while (itr.hasNext()) {
            if (itr.next()!!.equals(element)) {
                return itr.nextIndex() - 1
            }
        }
        return -1
    }

    open override fun lastIndexOf(element: ID): Int {
        val itr = (entityList as MutableList<E>).listIterator(entityList.size)
        while (itr.hasPrevious()) {
            if (itr.previous()!!.equals(element)) {
                return itr.previousIndex() + 1
            }
        }
        return -1
    }

    open fun toArray(): Array<Any?> {
        val arr = arrayOfNulls<Any?>(entityList.size)
        var index = 0
        for (entity in entityList) {
            arr[index++] = toId(entity)
        }
        return arr
    }

    @Suppress("UNCHECKED_CAST")
    open fun <T> toArray(a: Array<T>): Array<T> {
        var array = a
        val size = entityList.size
        if (size > array.size) {
            array = arrayOfNulls<Any?>(size) as Array<T>
        }
        var index = 0
        for (entity in entityList) {
            array[index++] = toId(entity) as T
        }
        return array
    }

    open override fun get(index: Int): ID = toId(entityList[index])

    open override fun hashCode(): Int {
        var hashCode = 1
        for (entity in entityList) {
            hashCode = 31 * hashCode + toId(entity)!!.hashCode()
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
        if (entityList.size != other.size) {
            return false
        }
        val entityItr = entityList.iterator()
        val otherItr = other.iterator()
        while (entityItr.hasNext() && otherItr.hasNext()) {
            if (!toId(entityItr.next())!!.equals(otherItr.next())) {
                return false
            }
        }
        return !(entityItr.hasNext() || otherItr.hasNext())
    }

    open override fun toString(): String {
        val itr = entityList.iterator()
        if (!itr.hasNext()) {
            return "[]"
        }
        val sb = StringBuilder()
        sb.append('[')
        while (true) {
            val entity = itr.next()
            sb.append(toId(entity))
            if (!itr.hasNext()) {
                return sb.append(']').toString()
            }
            sb.append(',').append(' ')
        }
    }

    @Suppress("UNCHECKED_CAST")
    open fun toId(entity: E): ID =
        (entity as ImmutableSpi).__get(idPropId) as ID

    internal abstract class Itr<E, ID>(
        @JvmField internal val owner: AbstractIdViewList<E, ID>,
        @JvmField internal val itr: MutableListIterator<E>
    ) : MutableListIterator<ID> {

        open override fun hasNext(): Boolean = itr.hasNext()

        open override fun next(): ID = owner.toId(itr.next())

        open override fun hasPrevious(): Boolean = itr.hasPrevious()

        open override fun previous(): ID = owner.toId(itr.previous())

        open override fun nextIndex(): Int = itr.nextIndex()

        open override fun previousIndex(): Int = itr.previousIndex()
    }
}
