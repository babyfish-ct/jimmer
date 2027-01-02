package org.babyfish.jimmer.sql.runtime

import org.babyfish.jimmer.sql.SqlClientBuilder

fun interface Customizer {

    @Throws(Exception::class)
    fun customize(builder: SqlClientBuilder)
}
