package org.babyfish.jimmer.sql.loader

import org.babyfish.jimmer.meta.ImmutableProp
import org.babyfish.jimmer.sql.TransientResolver
import org.jetbrains.annotations.ApiStatus
import java.sql.Connection

@ApiStatus.Experimental
open class TransientResolverContext private constructor(
    private val parent: TransientResolverContext?,
    private val con: Connection,
    open val prop: ImmutableProp,
    open val resolver: TransientResolver<*, *>,
    open val sourceIds: Set<Any>
) {

    open val connection: Connection
        get() = con

    companion object {

        private val CONTEXT_LOCAL = ThreadLocal<TransientResolverContext?>()

        @JvmStatic
        fun push(
            con: Connection,
            prop: ImmutableProp,
            resolver: TransientResolver<*, *>,
            sourceIds: Collection<@JvmSuppressWildcards Any>
        ): TransientResolverContext {
            val sourceIdSet: Set<Any> = if (sourceIds is Set<*>) {
                @Suppress("UNCHECKED_CAST")
                sourceIds as Set<Any>
            } else {
                LinkedHashSet(sourceIds)
            }
            val parent = CONTEXT_LOCAL.get()
            var ancestor = parent
            while (ancestor != null) {
                if (ancestor.resolver == resolver) {
                    val intersect = intersect(sourceIdSet, ancestor.sourceIds)
                    if (intersect != null) {
                        throw IllegalStateException(
                            "Discover the dead recursion of transient resolver invocations, " +
                                "transient resolver: " +
                                ancestor.resolver +
                                "sourceIds: " + intersect
                        )
                    }
                }
                ancestor = ancestor.parent
            }
            val ctx = TransientResolverContext(
                parent,
                con,
                prop,
                resolver,
                sourceIdSet
            )
            CONTEXT_LOCAL.set(ctx)
            return ctx
        }

        @JvmStatic
        fun pop(ctx: TransientResolverContext) {
            CONTEXT_LOCAL.set(ctx.parent)
        }

        @JvmStatic
        fun peek(): TransientResolverContext? = CONTEXT_LOCAL.get()

        private fun intersect(a: Set<Any>, b: Set<Any>): List<Any>? {
            if (a.size > b.size) {
                return intersect(b, a)
            }
            var intersect: MutableList<Any>? = null
            for (e in a) {
                if (b.contains(e)) {
                    val list = intersect
                    if (list == null) {
                        intersect = arrayListOf(e)
                    } else {
                        list.add(e)
                    }
                }
            }
            return intersect
        }
    }
}
