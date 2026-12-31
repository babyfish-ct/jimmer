package org.babyfish.jimmer.sql.meta

open class LogicalDeletedLongGenerator : LogicalDeletedValueGenerator<Long> {

    override fun generate(): Long = System.currentTimeMillis()
}
