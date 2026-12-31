package org.babyfish.jimmer.sql.ast.impl.util

abstract class AbstractIdentityDataManager<K, V> {

    private val tab: Array<Node<K, V>?> = arrayOfNulls<Node<K, V>>(CAPACITY)

    protected open fun getValue(key: K): V? {
        var h = System.identityHashCode(key)
        h = h xor (h ushr 16)
        var node = tab[(CAPACITY - 1) and h]
        while (node != null) {
            if (node.key === key) {
                return node.value
            }
            node = node.next
        }
        return null
    }

    protected open fun getOrCreateValue(key: K): V {
        var h = System.identityHashCode(key)
        h = h xor (h ushr 16)
        val index = (CAPACITY - 1) and h
        val startNode = tab[index]
        var node = startNode
        while (node != null) {
            if (node.key === key) {
                return node.value
            }
            node = node.next
        }
        val value = createValue(key)
        tab[index] = Node(h, key, value, startNode)
        return value
    }

    protected open fun putValue(key: K, value: V): Boolean {
        var h = System.identityHashCode(key)
        h = h xor (h ushr 16)
        val index = (CAPACITY - 1) and h
        val startNode = tab[index]
        var node = startNode
        while (node != null) {
            if (node.key === key) {
                node.value = value
                return false
            }
            node = node.next
        }
        tab[index] = Node(h, key, value, startNode)
        return true
    }

    protected abstract fun createValue(key: K): V

    private class Node<K, V>(
        val hash: Int,
        val key: K,
        var value: V,
        val next: Node<K, V>?
    )

    companion object {
        private const val CAPACITY = 8
    }
}
