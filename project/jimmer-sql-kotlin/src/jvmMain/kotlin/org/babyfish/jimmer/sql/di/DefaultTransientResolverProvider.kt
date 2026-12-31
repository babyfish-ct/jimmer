package org.babyfish.jimmer.sql.di

import org.babyfish.jimmer.sql.JSqlClient
import org.babyfish.jimmer.sql.Transient
import org.babyfish.jimmer.sql.TransientResolver
import org.babyfish.jimmer.sql.runtime.JSqlClientImplementor
import java.lang.reflect.Constructor

open class DefaultTransientResolverProvider protected constructor() : TransientResolverProvider {

    @Throws(Exception::class)
    override fun get(
        type: Class<TransientResolver<*, *>>,
        sqlClient: JSqlClient
    ): TransientResolver<*, *> {
        var constructor: Constructor<*>? = null
        try {
            constructor = type.getConstructor()
        } catch (ex: NoSuchMethodException) {
            // Do nothing
        }
        if (constructor != null) {
            return constructor.newInstance() as TransientResolver<*, *>
        }

        try {
            constructor = type.getConstructor(JSqlClient::class.java)
        } catch (ex: NoSuchMethodException) {
            // Do nothing
        }
        if (constructor != null) {
            return constructor.newInstance(sqlClient) as TransientResolver<*, *>
        }

        val kSqlClientClass = K_SQL_CLIENT_CLASS
        if (kSqlClientClass != null) {
            try {
                constructor = type.getConstructor(kSqlClientClass)
            } catch (ex: NoSuchMethodException) {
                // Do nothing
            }
            if (constructor != null) {
                val kSqlClient = K_SQL_CLIENT_IMPL_CONSTRUCTOR!!.newInstance(sqlClient)
                return constructor.newInstance(kSqlClient) as TransientResolver<*, *>
            }
        }

        throw IllegalArgumentException(
            "The resolve type \"" +
                type.name +
                "\", it is not managed by IOC framework, but does not support default constructor or " +
                "constructor accepts SqlClient"
        )
    }

    @Throws(Exception::class)
    override fun get(ref: String, sqlClient: JSqlClient): TransientResolver<*, *> {
        throw UnsupportedOperationException(
            "The `ref` of \"@" +
                Transient::class.java.name +
                "\" is not supported by \"" +
                javaClass.name +
                "\""
        )
    }

    companion object {

        @JvmField
        val INSTANCE: DefaultTransientResolverProvider = DefaultTransientResolverProvider()

        private val K_SQL_CLIENT_CLASS: Class<*>?

        private val K_SQL_CLIENT_IMPL_CONSTRUCTOR: Constructor<*>?

        init {
            var kSqlClientClass: Class<*>? = null
            try {
                kSqlClientClass = Class.forName("org.babyfish.jimmer.sql.kt.KSqlClient")
            } catch (ex: ClassNotFoundException) {
            }

            var kSqlClientImplConstructor: Constructor<*>? = null
            if (kSqlClientClass != null) {
                try {
                    val kSqlClientImplClass = Class.forName("org.babyfish.jimmer.sql.kt.impl.KSqlClientImpl")
                    kSqlClientImplConstructor = kSqlClientImplClass.getConstructor(JSqlClientImplementor::class.java)
                } catch (ex: ClassNotFoundException) {
                    throw AssertionError("Internal bug", ex)
                } catch (ex: NoSuchMethodException) {
                    throw AssertionError("Internal bug", ex)
                }
            }

            K_SQL_CLIENT_CLASS = kSqlClientClass
            K_SQL_CLIENT_IMPL_CONSTRUCTOR = kSqlClientImplConstructor
        }
    }
}
