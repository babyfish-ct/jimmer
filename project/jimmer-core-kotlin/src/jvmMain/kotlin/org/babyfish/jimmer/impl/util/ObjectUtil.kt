package org.babyfish.jimmer.impl.util

import java.util.function.Supplier

object ObjectUtil {

    @JvmStatic
    @SafeVarargs
    fun <T> firstNonNullOf(vararg suppliers: Supplier<out T>): T {
        val result = optionalFirstNonNullOf(*suppliers)
        if (result != null) {
            return result
        }
        throw IllegalStateException(
            "No supplier of \"${suppliers.contentToString()}\" supplies non null value"
        )
    }

    @JvmStatic
    @SafeVarargs
    fun <T> optionalFirstNonNullOf(vararg suppliers: Supplier<out T>): T? {
        for (supplier in suppliers) {
            val value = supplier.get()
            if (value != null) {
                return value
            }
        }
        return null
    }
}
