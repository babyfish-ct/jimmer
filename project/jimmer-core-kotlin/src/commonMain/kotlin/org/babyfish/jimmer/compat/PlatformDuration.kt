package org.babyfish.jimmer.compat

/**
 * Platform-neutral duration token.
 *
 * On the JVM this is an actual typealias for `java.time.Duration`; native
 * targets use a small wrapper around `kotlin.time.Duration`.
 */
expect class PlatformDuration

expect fun zeroDuration(): PlatformDuration

expect fun durationOfMinutes(minutes: Int): PlatformDuration
