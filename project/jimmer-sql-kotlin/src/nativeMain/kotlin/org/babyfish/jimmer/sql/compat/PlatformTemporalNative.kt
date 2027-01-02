package org.babyfish.jimmer.sql.compat

actual open class PlatformDate actual constructor(
    private val millis: Long
) : Comparable<PlatformDate> {
    actual fun getTime(): Long = millis
    actual override fun compareTo(other: PlatformDate): Int = millis.compareTo(other.millis)
    override fun equals(other: Any?): Boolean = other is PlatformDate && millis == other.millis
    override fun hashCode(): Int = millis.hashCode()
    override fun toString(): String = "PlatformDate($millis)"
}

actual interface PlatformTemporal
