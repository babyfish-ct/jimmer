package org.babyfish.jimmer.sql.ast.impl.util

import java.util.Collections
import java.util.ConcurrentModificationException
import java.util.NoSuchElementException
import java.util.function.BiPredicate
import java.util.function.Function

@Suppress("UNCHECKED_CAST")
class IdentityMap<K, V> : ImNode<K, V>(0, null as K, null as V, null, null, null), Iterable<V> {

    private var tab: Array<ImNode<K, V>?>? = null

    private var modCount: Int = 0

    init {
        before = this
        after = this
    }

    fun put(key: K, value: V): V? {
        val t = tab ?: arrayOfNulls<ImNode<K, V>>(CAPACITY).also { tab = it }
        var h = System.identityHashCode(key)
        h = h xor (h ushr 16)
        val index = (CAPACITY - 1) and h
        val startNode = t[index]
        var node = startNode
        while (node != null) {
            if (node.key === key) {
                val oldValue = node.value
                node.value = value
                modCount++
                return oldValue
            }
            node = node.next
        }
        val last = before
        val newNode = ImNode(h, key, value, startNode, last, this)
        last.after = newNode
        before = newNode
        t[index] = newNode
        modCount++
        return null
    }

    fun get(key: K): V? {
        val t = tab ?: return null
        var h = System.identityHashCode(key)
        h = h xor (h ushr 16)
        val index = (CAPACITY - 1) and h
        var node = t[index]
        while (node != null) {
            if (node.key === key) {
                return node.value
            }
            node = node.next
        }
        return null
    }

    fun isEmpty(): Boolean = after === this

    fun replaceAll(replacer: Function<V, V>?) {
        if (replacer == null) {
            return
        }
        val t = tab ?: return
        for (node in t) {
            var n = node
            while (n != null) {
                n.value = replacer.apply(n.value)
                modCount++
                n = n.next
            }
        }
    }

    fun removeAll(predicate: BiPredicate<K, V>?) {
        if (predicate == null || after === this) {
            return
        }
        val t = tab!!
        var node = this.after
        while (node !== this) {
            if (predicate.test(node.key, node.value)) {
                node.before.after = node.after
                node.after.before = node.before
                val index = node.hash and (CAPACITY - 1)
                var p: ImNode<K, V>? = null
                var n = t[index]
                while (n != null) {
                    if (node === n) {
                        if (p != null) {
                            p.next = n.next
                        } else {
                            t[index] = n.next
                        }
                        break
                    }
                    p = n
                    n = n.next
                }
                modCount++
            }
            node = node.after
        }
    }

    override fun iterator(): Iterator<V> =
        if (after === this) {
            Collections.emptyIterator()
        } else {
            Itr()
        }

    override fun toString(): String {
        if (after === this) {
            return "{}"
        }
        val builder = StringBuilder("{")
        var addComma = false
        var n = after
        while (n !== this) {
            if (addComma) {
                builder.append(", ")
            } else {
                addComma = true
            }
            builder.append(n.key).append(": ").append(n.value)
            n = n.after
        }
        builder.append('}')
        return builder.toString()
    }

    private inner class Itr : Iterator<V> {

        private val modCount: Int = this@IdentityMap.modCount

        private var current: ImNode<K, V> = this@IdentityMap.after

        override fun hasNext(): Boolean {
            if (this@IdentityMap.modCount != modCount) {
                throw ConcurrentModificationException()
            }
            return current !== this@IdentityMap
        }

        override fun next(): V {
            if (this@IdentityMap.modCount != modCount) {
                throw ConcurrentModificationException()
            }
            if (current === this@IdentityMap) {
                throw NoSuchElementException()
            }
            val v = current.value
            current = current.after
            return v
        }
    }

    companion object {
        private const val CAPACITY = 8
    }
}

open class ImNode<K, V> @Suppress("UNCHECKED_CAST") internal constructor(
    @JvmField internal val hash: Int,
    @JvmField internal val key: K,
    @JvmField internal var value: V,
    @JvmField internal var next: ImNode<K, V>?,
    initialBefore: ImNode<K, V>?,
    initialAfter: ImNode<K, V>?
) {

    @JvmField
    internal var before: ImNode<K, V> = initialBefore ?: this

    @JvmField
    internal var after: ImNode<K, V> = initialAfter ?: this
}
