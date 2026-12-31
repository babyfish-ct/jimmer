package org.babyfish.jimmer.sql.di

fun interface AopProxyProvider {

    fun getTargetClass(proxy: Any?): Class<*>?
}
