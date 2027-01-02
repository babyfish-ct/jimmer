package org.babyfish.jimmer.sql

import kotlin.jvm.JvmStatic
import org.babyfish.jimmer.sql.compat.PlatformClass
import org.babyfish.jimmer.sql.dialect.Dialect
import org.babyfish.jimmer.sql.runtime.ScalarProvider

object ScalarProviderUtils {

    @JvmStatic
    fun <T : Any> toSql(
        literal: T,
        scalarProvider: ScalarProvider<T, *>,
        dialect: Dialect
    ): Any? {
        val sqlValue = scalarProvider.toSql(literal)
        return if (scalarProvider.isJsonScalar()) {
            dialect.jsonToBaseValue(sqlValue as String)
        } else {
            sqlValue
        }
    }

    @JvmStatic
    fun getSqlType(
        scalarProvider: ScalarProvider<*, *>,
        dialect: Dialect
    ): PlatformClass<*> =
        if (scalarProvider.isJsonScalar()) dialect.jsonBaseType else scalarProvider.sqlType
}
