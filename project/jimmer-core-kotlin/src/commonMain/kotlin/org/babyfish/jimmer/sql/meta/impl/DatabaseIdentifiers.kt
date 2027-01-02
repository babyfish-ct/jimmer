package org.babyfish.jimmer.sql.meta.impl

expect object DatabaseIdentifiers {
    fun comparableIdentifier(identifier: String): String

    fun rawIdentifier(identifier: String): String
}
