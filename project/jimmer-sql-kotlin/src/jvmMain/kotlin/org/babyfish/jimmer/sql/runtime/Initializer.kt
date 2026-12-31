package org.babyfish.jimmer.sql.runtime

import org.babyfish.jimmer.sql.JSqlClient

fun interface Initializer {

    @Throws(Exception::class)
    fun initialize(sqlClient: JSqlClient)
}
