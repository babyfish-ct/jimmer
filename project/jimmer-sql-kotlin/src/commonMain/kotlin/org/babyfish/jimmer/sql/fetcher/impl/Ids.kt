package org.babyfish.jimmer.sql.fetcher.impl

import kotlin.jvm.JvmStatic

import org.babyfish.jimmer.runtime.ImmutableSpi

object Ids {

    @JvmStatic
    fun idOf(spi: ImmutableSpi?): Any? {
        if (spi == null) {
            return null
        }
        return spi.__get(spi.__type().idProp.id)
    }
}
