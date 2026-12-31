package org.babyfish.jimmer.sql.ast.impl.util

open class IdentityPairSet<K1, K2> {

    private val tab: Array<Node<K1, K2>?> = arrayOfNulls(CAPACITY)

    open fun has(key1: K1, key2: K2): Boolean {
        var h = System.identityHashCode(key1) xor System.identityHashCode(key2)
        h = h xor (h ushr 16)
        val index = (CAPACITY - 1) and h
        var node = tab[index]
        while (node != null) {
            if (node.key1 === key1 && node.key2 === key2) {
                return true
            }
            node = node.next
        }
        return false
    }

    open fun add(key1: K1, key2: K2): Boolean {
        var h = System.identityHashCode(key1) xor System.identityHashCode(key2)
        h = h xor (h ushr 16)
        val index = (CAPACITY - 1) and h
        val startNode = tab[index]
        var node = startNode
        while (node != null) {
            if (node.key1 === key1 && node.key2 === key2) {
                return false
            }
            node = node.next
        }
        tab[index] = Node(h, key1, key2, startNode)
        return true
    }

    private class Node<K1, K2>(
        val hash: Int,
        val key1: K1,
        val key2: K2,
        val next: Node<K1, K2>?
    )

    companion object {
        private const val CAPACITY = 8
    }
}
