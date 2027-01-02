package org.babyfish.jimmer.impl.util

import java.util.function.Function

open class ClassCache<V>(
    private val creator: Function<Class<*>, V>
) : ClassValue<V>() {

    protected override fun computeValue(type: Class<*>): V =
        creator.apply(type)
}
