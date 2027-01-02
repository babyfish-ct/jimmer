package org.babyfish.jimmer.sql.di

import org.babyfish.jimmer.sql.compat.PlatformClass

fun interface AopProxyProvider {

    fun getTargetClass(proxy: Any?): PlatformClass<*>?
}
