package org.babyfish.jimmer.sql.meta

interface LogicalDeletedValueGenerator<T> {

    fun generate(): T

    open class None : LogicalDeletedValueGenerator<Any> {

        override fun generate(): Any {
            throw UnsupportedOperationException()
        }
    }
}
