package org.babyfish.jimmer.sql.ast

import java.util.Optional
import java.util.concurrent.TimeUnit

enum class SqlTimeUnit {

    NANOSECONDS,
    MICROSECONDS,
    MILLISECONDS,
    SECONDS,
    MINUTES,
    HOURS,
    DAYS,
    WEEKS,
    MONTHS,
    QUARTERS,
    YEARS,
    DECADES,
    CENTURIES;

    fun toJdkTimeUnit(): Optional<TimeUnit> =
        when (this) {
            NANOSECONDS -> Optional.of(TimeUnit.NANOSECONDS)
            MICROSECONDS -> Optional.of(TimeUnit.MICROSECONDS)
            MILLISECONDS -> Optional.of(TimeUnit.MILLISECONDS)
            SECONDS -> Optional.of(TimeUnit.SECONDS)
            MINUTES -> Optional.of(TimeUnit.MINUTES)
            HOURS -> Optional.of(TimeUnit.HOURS)
            DAYS -> Optional.of(TimeUnit.DAYS)
            else -> Optional.empty()
        }

    companion object {

        @JvmStatic
        fun fromJdkTimeUnit(jdkTimeUnit: TimeUnit): SqlTimeUnit =
            when (jdkTimeUnit) {
                TimeUnit.NANOSECONDS -> NANOSECONDS
                TimeUnit.MICROSECONDS -> MICROSECONDS
                TimeUnit.MILLISECONDS -> MILLISECONDS
                TimeUnit.SECONDS -> SECONDS
                TimeUnit.MINUTES -> MINUTES
                TimeUnit.HOURS -> HOURS
                TimeUnit.DAYS -> DAYS
                else -> throw IllegalArgumentException("Unsupported jdk timeunit")
            }
    }
}
