package org.babyfish.jimmer.compat

/**
 * Platform-neutral UUID token.
 *
 * On the JVM this is an actual typealias for `java.util.UUID` so existing JVM
 * source and binary APIs continue to use `java.util.UUID`. Native targets use
 * Kotlin's multiplatform `kotlin.uuid.Uuid`.
 */
expect class PlatformUuid {
    override fun toString(): String
}

expect fun randomUuid(): PlatformUuid
