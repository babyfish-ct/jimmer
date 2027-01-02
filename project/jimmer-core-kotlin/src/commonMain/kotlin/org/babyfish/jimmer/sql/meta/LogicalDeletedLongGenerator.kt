package org.babyfish.jimmer.sql.meta

import kotlinx.datetime.Instant
import kotlin.time.Clock
import kotlin.time.ExperimentalTime

open class LogicalDeletedLongGenerator : LogicalDeletedValueGenerator<Long> {

    @OptIn(ExperimentalTime::class)
    override fun generate(): Long {
        val now: Instant = Clock.System.now()
        return now.toEpochMilliseconds()
    }
}
