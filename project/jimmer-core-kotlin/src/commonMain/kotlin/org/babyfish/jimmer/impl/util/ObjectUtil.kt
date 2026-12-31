package org.babyfish.jimmer.impl.util

import kotlin.jvm.JvmStatic
import org.babyfish.jimmer.compat.PlatformSupplier

object ObjectUtil {

    @JvmStatic
    fun <T> firstNonNullOf(vararg suppliers: PlatformSupplier<out T>): T {
        val result = optionalFirstNonNullOf(*suppliers)
        if (result != null) {
            return result
        }
        throw IllegalStateException(
            "No supplier of \"${suppliers.contentToString()}\" supplies non null value"
        )
    }

    @JvmStatic
    fun <T> optionalFirstNonNullOf(vararg suppliers: PlatformSupplier<out T>): T? {
        for (supplier in suppliers) {
            val value = supplier.get()
            if (value != null) {
                return value
            }
        }
        return null
    }
}
