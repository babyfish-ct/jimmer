package org.babyfish.jimmer.compat

actual typealias PlatformDuration = java.time.Duration

actual fun zeroDuration(): PlatformDuration = java.time.Duration.ZERO

actual fun durationOfMinutes(minutes: Int): PlatformDuration = java.time.Duration.ofMinutes(minutes.toLong())
