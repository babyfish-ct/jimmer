package org.babyfish.jimmer.sql.runtime

import org.babyfish.jimmer.meta.ImmutableProp
import java.util.LinkedHashSet

fun interface PropScalarProviderFactory {

    fun createScalarProvider(prop: ImmutableProp): ScalarProvider<*, *>?

    companion object {

        @JvmStatic
        fun combine(
            a: PropScalarProviderFactory?,
            b: PropScalarProviderFactory?,
        ): PropScalarProviderFactory? = CombinedPropScalarProviderFactory.combine(a, b)
    }
}

class CombinedPropScalarProviderFactory private constructor(
    private val arr: Array<PropScalarProviderFactory>,
) : PropScalarProviderFactory {

    override fun createScalarProvider(prop: ImmutableProp): ScalarProvider<*, *>? {
        var provider: ScalarProvider<*, *>? = null
        var factory: PropScalarProviderFactory? = null
        for (f in arr) {
            val p = f.createScalarProvider(prop)
            if (p == null) {
                continue
            }
            if (provider == null) {
                provider = p
                factory = f
            } else if (provider != p) {
                throw IllegalStateException(
                    "Conflict PropScalarProviderFactories \"" +
                        factory +
                        "\" and \"" +
                        f +
                        "\", they create different scalar provider for the property \"" +
                        prop +
                        "\""
                )
            }
        }
        return provider
    }

    companion object {

        @JvmStatic
        fun combine(
            a: PropScalarProviderFactory?,
            b: PropScalarProviderFactory?,
        ): PropScalarProviderFactory? {
            if (a == null) {
                return b
            }
            if (b == null) {
                return a
            }
            val set = LinkedHashSet<PropScalarProviderFactory>()
            if (a is CombinedPropScalarProviderFactory) {
                set.addAll(a.arr.asList())
            } else {
                set.add(a)
            }
            if (b is CombinedPropScalarProviderFactory) {
                set.addAll(b.arr.asList())
            } else {
                set.add(b)
            }
            if (set.isEmpty()) {
                return null
            }
            if (set.size == 1) {
                return set.iterator().next()
            }
            return CombinedPropScalarProviderFactory(set.toTypedArray())
        }
    }
}
