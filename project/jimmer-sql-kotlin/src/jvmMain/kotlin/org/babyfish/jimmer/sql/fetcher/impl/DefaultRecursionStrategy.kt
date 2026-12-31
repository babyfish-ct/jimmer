package org.babyfish.jimmer.sql.fetcher.impl

import org.babyfish.jimmer.sql.fetcher.RecursionStrategy

class DefaultRecursionStrategy<E> private constructor(private val depth: Int) : RecursionStrategy<E> {

    fun getDepth(): Int = depth

    override fun isRecursive(args: RecursionStrategy.Args<E>): Boolean =
        args.depth < depth

    companion object {

        private val DEFAULTS: Array<DefaultRecursionStrategy<*>> =
            Array<DefaultRecursionStrategy<*>>(10) { DefaultRecursionStrategy<Any?>(it) }

        private val UNLIMITED: DefaultRecursionStrategy<*> =
            DefaultRecursionStrategy<Any?>(Int.MAX_VALUE)

        @Suppress("UNCHECKED_CAST")
        @JvmStatic
        fun <E> of(depth: Int): DefaultRecursionStrategy<E> {
            if (depth == Int.MAX_VALUE) {
                return UNLIMITED as DefaultRecursionStrategy<E>
            }
            if (depth < DEFAULTS.size) {
                return DEFAULTS[maxOf(depth, 0)] as DefaultRecursionStrategy<E>
            }
            return DefaultRecursionStrategy(depth)
        }
    }
}
