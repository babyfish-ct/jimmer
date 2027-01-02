package org.babyfish.jimmer.sql.ast.impl.mutation

import org.babyfish.jimmer.meta.getProp
import org.babyfish.jimmer.meta.immutableObjectGetDiscriminator
import org.babyfish.jimmer.meta.immutablePropIsDiscriminator
import org.babyfish.jimmer.meta.PropId
import org.babyfish.jimmer.runtime.ImmutableSpi

class EntitySet<E>(private val propIds: Array<PropId>) :
    EsNode<E>(0, null, null, null, null),
    EntityCollection<E>,
    MutableCollection<E> {

    private var tab: Array<EsNode<E>?>? = null

    private var count: Int = 0

    private var modCount: Int = 0

    init {
        before = this
        after = this
    }

    override fun isEmpty(): Boolean =
        after === this

    override val size: Int
        get() = count

    override fun contains(element: E): Boolean {
        val tab = tab ?: return false
        var hash = hashOf(element as ImmutableSpi)
        hash = hash xor (hash ushr 16)
        val index = (tab.size - 1) and hash
        var node = tab[index]
        while (node != null) {
            if (node.hash == hash && eq(node.data as ImmutableSpi, element as ImmutableSpi)) {
                return true
            }
            node = node.next
        }
        return false
    }

    override fun containsAll(elements: Collection<E>): Boolean {
        for (o in elements) {
            if (!contains(o)) {
                return false
            }
        }
        return true
    }

    @Suppress("UNCHECKED_CAST")
    override fun add(element: E): Boolean {
        var tab = tab
        if (tab == null) {
            tab = arrayOfNulls<EsNode<E>>(INIT_CAPACITY)
            this.tab = tab
        }
        var hash = hashOf(element as ImmutableSpi)
        hash = hash xor (hash ushr 16)
        val index = (tab.size - 1) and hash
        val startNode = tab[index]
        var node = startNode
        while (node != null) {
            if (node.hash == hash && eq(node.data as ImmutableSpi, element as ImmutableSpi)) {
                node.merge(element)
                modCount++
                grow()
                return false
            }
            node = node.next
        }
        val last = before!!
        val newNode = EsNode(hash, element, startNode, last, this)
        last.after = newNode
        before = newNode
        tab[index] = newNode
        modCount++
        count++
        grow()
        return true
    }

    @Suppress("UNCHECKED_CAST")
    private fun grow() {
        val tab = tab!!
        val tabLen = tab.size
        if (count <= tabLen) {
            return
        }
        val newTabLen = if (tabLen > 4096) tabLen shl 1 else tabLen shl 3
        val newTab = arrayOfNulls<EsNode<E>>(newTabLen)
        var node = after
        while (node != null && node !== this) {
            val current = node
            val index = (newTabLen - 1) and current.hash
            current.next = newTab[index]
            newTab[index] = current
            node = current.after
        }
        this.tab = newTab
    }

    override fun remove(element: E): Boolean {
        throw UnsupportedOperationException()
    }

    override fun addAll(elements: Collection<E>): Boolean {
        var modified = false
        for (e in elements) {
            val added = add(e)
            modified = modified or added
        }
        return modified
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

    override fun iterator(): MutableIterator<E> {
        if (after === this) {
            return mutableListOf<E>().iterator()
        }
        return EntityItr(this)
    }

    fun first(): E {
        val after = after!!
        if (after === this) {
            throw NoSuchElementException()
        }
        return after.data as E
    }

    override fun items(): Iterable<EntityCollection.Item<E>> =
        Items()

    override fun toString(): String {
        val builder = StringBuilder()
        builder.append("[")
        var addComma = false
        for (e in this) {
            if (addComma) {
                builder.append(", ")
            } else {
                addComma = true
            }
            builder.append(e)
        }
        builder.append("]")
        return builder.toString()
    }

    private fun hashOf(spi: ImmutableSpi): Int {
        var hash = 1
        for (i in propIds.size - 1 downTo 0) {
            val v = valueOf(spi, propIds[i])
            hash = hash * 31 + (v?.hashCode() ?: 0)
        }
        return hash
    }

    private fun eq(a: ImmutableSpi, b: ImmutableSpi): Boolean {
        for (i in propIds.size - 1 downTo 0) {
            val v1 = valueOf(a, propIds[i])
            val v2 = valueOf(b, propIds[i])
            if (v1 != v2) {
                return false
            }
        }
        return true
    }

    private fun valueOf(spi: ImmutableSpi, propId: PropId): Any? {
        if (!spi.__isLoaded(propId) && immutablePropIsDiscriminator(spi.__type().getProp(propId))) {
            val value = immutableObjectGetDiscriminator(spi)
            if (value != null) {
                return value
            }
        }
        return spi.__get(propId)
    }

    private abstract class AbstractItr<E, R>(private val owner: EntitySet<E>) : MutableIterator<R> {

        private var modCount: Int = owner.modCount

        private var current: EsNode<E>? = owner.after

        private var ret: EsNode<E>? = null

        override fun hasNext(): Boolean {
            if (owner.modCount != modCount) {
                throw ConcurrentModificationException()
            }
            return current !== owner
        }

        protected fun nextItem(): EntityCollection.Item<E> {
            if (owner.modCount != modCount) {
                throw ConcurrentModificationException()
            }
            if (current === owner) {
                throw NoSuchElementException()
            }
            val item: EntityCollection.Item<E> = current!!
            ret = current
            current = current!!.after
            return item
        }

        override fun remove() {
            if (owner.modCount != modCount) {
                throw ConcurrentModificationException()
            }
            val ret = ret ?: throw IllegalStateException()
            val index = (owner.tab!!.size - 1) and ret.hash
            var prev: EsNode<E>? = null
            var n = owner.tab!![index]
            while (n != null) {
                if (n === ret) {
                    if (prev != null) {
                        prev.next = n.next
                    } else {
                        owner.tab!![index] = n.next
                    }
                    break
                }
                prev = n
                n = n.next
            }
            ret.before!!.after = ret.after
            ret.after!!.before = ret.before
            owner.count--
            modCount = ++owner.modCount
        }
    }

    private class EntityItr<E>(owner: EntitySet<E>) : AbstractItr<E, E>(owner) {

        override fun next(): E =
            nextItem().getEntity()
    }

    private class ItemItr<E>(owner: EntitySet<E>) : AbstractItr<E, EntityCollection.Item<E>>(owner) {

        override fun next(): EntityCollection.Item<E> =
            nextItem()
    }

    private inner class Items : Iterable<EntityCollection.Item<E>> {

        override fun iterator(): Iterator<EntityCollection.Item<E>> =
            ItemItr(this@EntitySet)

        override fun toString(): String {
            val builder = StringBuilder()
            builder.append('[')
            var addComma = false
            for (item in this@EntitySet.items()) {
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

    companion object {
        private const val INIT_CAPACITY = 8
    }
}

open class EsNode<E>(
    val hash: Int,
    var data: E?,
    var next: EsNode<E>?,
    var before: EsNode<E>?,
    var after: EsNode<E>?
) : EntityCollection.Item<E> {

    var originalArr: Array<E?>? = null

    var originalCount: Int = 1

    @Suppress("UNCHECKED_CAST")
    fun merge(data: E) {
        if (this.data === data) {
            return
        }
        val arrLen = originalArr?.size ?: 1
        if (originalCount >= arrLen) {
            val arr = arrayOfNulls<Any?>(arrLen * 2) as Array<E?>
            if (arrLen == 1) {
                arr[0] = this.data
            } else {
                val old = originalArr!!
                for (i in 0 until arrLen) {
                    arr[i] = old[i]
                }
            }
            this.originalArr = arr
        }
        originalArr!![originalCount++] = data
        this.data = data
    }

    override fun getEntity(): E =
        data as E

    override fun getOriginalEntities(): Iterable<E> =
        Original()

    override fun toString(): String {
        if (originalArr == null) {
            return "{\"entity\":" +
                data +
                "}"
        }
        return "{entity:" +
            data +
            ",originalEntities:" +
            getOriginalEntities() +
            "}"
    }

    private inner class Original : Iterable<E> {

        override fun iterator(): Iterator<E> {
            if (originalArr == null) {
                return SingleItr(data as E)
            }
            return MultipleItr(originalArr!!, originalCount)
        }

        override fun toString(): String {
            val builder = StringBuilder()
            builder.append('[')
            var addComma = false
            for (e in this) {
                if (addComma) {
                    builder.append(", ")
                } else {
                    addComma = true
                }
                builder.append(e)
            }
            builder.append(']')
            return builder.toString()
        }
    }

    private class SingleItr<E>(private var data: E?) : Iterator<E> {

        override fun hasNext(): Boolean =
            data != null

        override fun next(): E {
            val data = data ?: throw NoSuchElementException()
            this.data = null
            return data
        }
    }

    private class MultipleItr<E>(
        private val arr: Array<E?>,
        private val len: Int
    ) : Iterator<E> {

        private var index: Int = 0

        override fun hasNext(): Boolean =
            index < len

        override fun next(): E {
            if (index >= len) {
                throw NoSuchElementException()
            }
            return arr[index++] as E
        }
    }
}
