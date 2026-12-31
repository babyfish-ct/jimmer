package org.babyfish.jimmer.sql.di

import org.babyfish.jimmer.sql.JSqlClient
import java.lang.reflect.Constructor

actual interface StrategyProvider<T> {

    @Throws(Exception::class)
    @Suppress("UNCHECKED_CAST")
    fun get(
        type: Class<T>,
        sqlClient: JSqlClient
    ): T {
        var constructor: Constructor<*>? = null
        try {
            constructor = type.getConstructor()
        } catch (ex: NoSuchMethodException) {
            // Do nothing
        }
        if (constructor != null) {
            return constructor.newInstance() as T
        }
        throw IllegalArgumentException(
            "Illegal type \"" +
                type.name +
                "\", it is not manged by IOC framework but does not support default constructor"
        )
    }

    @Throws(Exception::class)
    fun get(ref: String, sqlClient: JSqlClient): T {
        throw UnsupportedOperationException(
            "The `ref` " +
                "\" is not supported by \"" +
                javaClass.name +
                "\" which is not used to support IOC framework"
        )
    }
}
