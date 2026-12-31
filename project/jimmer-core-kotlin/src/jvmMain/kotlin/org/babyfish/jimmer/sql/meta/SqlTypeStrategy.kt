package org.babyfish.jimmer.sql.meta

interface SqlTypeStrategy {

    fun sqlType(elementType: Class<*>): String?

    fun arrayTypeSuffix(): String
}
