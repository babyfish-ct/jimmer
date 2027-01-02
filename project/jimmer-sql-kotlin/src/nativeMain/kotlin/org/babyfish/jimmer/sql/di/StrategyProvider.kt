package org.babyfish.jimmer.sql.di

import org.babyfish.jimmer.sql.SqlClient
import org.babyfish.jimmer.compat.PlatformClass

actual interface StrategyProvider<T> {

    fun get(type: PlatformClass<T>, sqlClient: SqlClient): T {
        throw UnsupportedOperationException(
            "The IOC strategy provider does not support creating strategy for \"${type.getName()}\""
        )
    }

    fun get(ref: String, sqlClient: SqlClient): T {
        throw UnsupportedOperationException(
            "The IOC strategy provider does not support strategy reference \"$ref\""
        )
    }
}
