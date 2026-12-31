package org.babyfish.jimmer.sql.runtime

import org.babyfish.jimmer.sql.SqlClient

fun interface Initializer {

    @Throws(Exception::class)
    fun initialize(sqlClient: SqlClient)
}
