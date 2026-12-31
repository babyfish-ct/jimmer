package org.babyfish.jimmer.sql.ast.impl.util

import java.util.NoSuchElementException
import java.util.function.BiPredicate

@JvmSuppressWildcards
abstract class AbstractDataManager<K, V> : DmNode<K, V>(), Iterable<V> {

    private val tab: Array<DmNode<K, V>?> = arrayOfNulls(CAPACITY)

    private var size: Int = 0

    protected fun getValue(key: K): V? {
        var h = hashCode(key)
        h = h xor (h ushr 16)
        var node = tab[(CAPACITY - 1) and h]
        while (node != null) {
            if (equals(key, node.nodeKey)) {
                return node.value
            }
            node = node.next
        }
        return null
    }

    protected fun putValue(key: K, value: V) {
        putValue(key, value, null)
    }

    protected fun putValue(key: K, value: V, valueLessBlock: BiPredicate<V, V>?) {
        var h = hashCode(key)
        h = h xor (h ushr 16)
        val index = (CAPACITY - 1) and h
        val startNode = tab[index]
        var node = startNode
        while (node != null) {
            if (equals(key, node.nodeKey)) {
                node.value = value
                return
            }
            node = node.next
        }
        var insertBefore: DmNode<K, V> = this
        if (valueLessBlock != null) {
            while (true) {
                val before = insertBefore.before
                if (before === this) {
                    break
                }
                if (!valueLessBlock.test(value, before.value)) {
                    break
                }
                insertBefore = before
            }
        }
        tab[index] = createNode(h, key, value, startNode, insertBefore)
        size++
    }

    fun isEmpty(): Boolean = size == 0

    fun size(): Int = size

    override fun iterator(): Iterator<V> = Itr()

    private inner class Itr : Iterator<V> {

        private var node: DmNode<K, V> = this@AbstractDataManager

        override fun hasNext(): Boolean = node.after !== this@AbstractDataManager

        override fun next(): V {
            val after = node.after
            if (after === this@AbstractDataManager) {
                throw NoSuchElementException()
            }
            node = after
            return after.value
        }
    }

    protected open fun hashCode(key: K): Int = (key as Any).hashCode()

    protected open fun equals(key1: K, key2: K): Boolean = (key1 as Any).equals(key2)

    companion object {

        private const val CAPACITY = 16

        private fun <K, V> createNode(
            h: Int,
            key: K,
            value: V,
            next: DmNode<K, V>?,
            after: DmNode<K, V>
        ): DmNode<K, V> {
            val node = DmNode(h, key, value, next)
            node.after = after
            node.before = after.before
            node.before.after = node
            node.after.before = node
            return node
        }
    }
}

open class DmNode<K, V> {

    @JvmField
    internal val hash: Int

    @JvmField
    internal val nodeKey: K

    @JvmField
    internal var value: V

    @JvmField
    internal var next: DmNode<K, V>?

    @JvmField
    internal var before: DmNode<K, V>

    @JvmField
    internal var after: DmNode<K, V>

    constructor() {
        hash = 0
        nodeKey = null as K
        value = null as V
        next = null
        before = this
        after = this
    }

    constructor(
        hash: Int,
        key: K,
        value: V,
        next: DmNode<K, V>?
    ) {
        this.hash = hash
        this.nodeKey = key
        this.value = value
        this.next = next
        this.before = this
        this.after = this
    }
}
