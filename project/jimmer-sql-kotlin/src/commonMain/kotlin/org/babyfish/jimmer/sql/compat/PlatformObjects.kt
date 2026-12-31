package org.babyfish.jimmer.sql.compat

/**
 * Platform-neutral replacements for the small subset of `java.util.Objects`
 * used by common SQL APIs.
 */
object PlatformObjects {

    fun <T : Any> requireNonNull(value: T?, message: String): T =
        value ?: throw NullPointerException(message)

    fun equals(a: Any?, b: Any?): Boolean =
        a?.equals(b) ?: (b == null)

    fun hashCode(value: Any?): Int =
        value?.hashCode() ?: 0

    fun hash(vararg values: Any?): Int {
        var result = 1
        for (value in values) {
            result = 31 * result + (value?.hashCode() ?: 0)
        }
        return result
    }
}
