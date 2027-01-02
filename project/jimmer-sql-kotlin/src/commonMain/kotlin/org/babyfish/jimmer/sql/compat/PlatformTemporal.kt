package org.babyfish.jimmer.sql.compat

/**
 * Platform-neutral date token. On the JVM this is `java.util.Date`; native
 * targets use a small epoch-millisecond value type.
 */
expect class PlatformDate : Comparable<PlatformDate> {
    constructor(millis: Long)
    fun getTime(): Long
    override fun compareTo(other: PlatformDate): Int
}

/** Marker for platform temporal values (`java.time.temporal.Temporal` on JVM). */
expect interface PlatformTemporal
