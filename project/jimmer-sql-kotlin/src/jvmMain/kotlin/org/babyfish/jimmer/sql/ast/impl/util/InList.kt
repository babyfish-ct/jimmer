package org.babyfish.jimmer.sql.ast.impl.util

@Suppress("UNCHECKED_CAST")
@JvmSuppressWildcards
open class InList<E>(
    private val values: Collection<E>,
    private val padding: Boolean,
    private val maximum: Int
) : Iterable<Iterable<@JvmSuppressWildcards E>> {

    private var committerHolder: CommitterImpl<E>? = null

    open fun committer(): Committer {
        val c = CommitterImpl<E>()
        committerHolder = c
        return c
    }

    override fun iterator(): Iterator<Iterable<E>> {
        val c = committerHolder
        if (c != null && c.owner != null) {
            throw IllegalStateException("Iterator requires no committer or new comitter")
        }
        return Itr(values.iterator(), c)
    }

    interface Committer {
        fun commit()
    }

    private inner class Itr(
        private val rawItr: Iterator<E>,
        private val committer: CommitterImpl<E>?
    ) : Iterator<Iterable<E>> {

        override fun hasNext(): Boolean = rawItr.hasNext()

        override fun next(): Iterable<E> = object : Iterable<E> {
            override fun iterator(): Iterator<E> = NestedItr(rawItr, committer)
        }
    }

    private inner class NestedItr(
        private val rawItr: Iterator<E>,
        private val committer: CommitterImpl<E>?
    ) : Iterator<E> {

        private var visited: Int = 0

        var value: E? = null

        init {
            val c = committer
            if (c != null) {
                c.owner = this
            }
        }

        override fun hasNext(): Boolean {
            val c = committer
            val committed = if (c != null) c.count else visited
            if (committed >= maximum) {
                if (c != null) {
                    c.reset()
                }
                return false
            }
            if (rawItr.hasNext()) {
                return true
            }
            if (c != null) {
                c.frozen = true
            }
            val has = this@InList.padding && (committed and (committed - 1)) != 0
            if (!has && c != null) {
                c.reset()
            }
            return has
        }

        override fun next(): E {
            val c = committer
            visited++
            if (c != null && c.frozen) {
                c.count++
            }
            if (!rawItr.hasNext()) {
                return value as E
            }
            if (c != null) {
                val next = rawItr.next()
                c.value = next
                return next
            }
            val next = rawItr.next()
            value = next
            return next
        }
    }

    private class CommitterImpl<E> : Committer {

        var count: Int = 0

        var frozen: Boolean = false

        var value: E? = null

        var owner: InList<E>.NestedItr? = null

        override fun commit() {
            if (!frozen) {
                count++
                owner!!.value = value
            }
        }

        fun reset() {
            count = 0
            frozen = false
        }
    }
}
