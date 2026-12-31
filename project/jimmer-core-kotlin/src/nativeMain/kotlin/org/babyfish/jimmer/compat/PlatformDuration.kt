package org.babyfish.jimmer.compat

import kotlin.time.Duration
import kotlin.time.Duration.Companion.minutes

actual class PlatformDuration internal constructor(internal val raw: Duration) {
    override fun equals(other: Any?): Boolean =
        other is PlatformDuration && raw == other.raw

    override fun hashCode(): Int = raw.hashCode()

    override fun toString(): String = raw.toString()
}

actual fun zeroDuration(): PlatformDuration = PlatformDuration(Duration.ZERO)

actual fun durationOfMinutes(minutes: Int): PlatformDuration = PlatformDuration(minutes.minutes)
