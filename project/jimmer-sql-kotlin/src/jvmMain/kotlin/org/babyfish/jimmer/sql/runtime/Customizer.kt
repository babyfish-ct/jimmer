package org.babyfish.jimmer.sql.runtime

import org.babyfish.jimmer.sql.JSqlClient

fun interface Customizer {

    @Throws(Exception::class)
    fun customize(builder: JSqlClient.Builder)
}
