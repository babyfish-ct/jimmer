package org.babyfish.jimmer.impl.util

import java.lang.reflect.InvocationHandler
import java.lang.reflect.Method

/**
 * Helper class for Kotlin.
 *
 * In Kotlin, `method.invoke(target, *args)` will throw NPE if `args` is null.
 * However, the `InvocationHandler` of JDK proxy may give null `args`.
 *
 * In Kotlin, `method.invoke(target, args)` is different from Java; it wraps `args` into a new array.
 * The better practice is to never use Kotlin to implement `InvocationHandler`.
 */
open class InvocationDelegate(
    private val target: Any?
) : InvocationHandler {

    @Throws(Throwable::class)
    override fun invoke(proxy: Any?, method: Method, args: Array<Any?>?): Any? =
        if (args == null) {
            method.invoke(target)
        } else {
            method.invoke(target, *args)
        }
}
