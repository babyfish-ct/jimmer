package org.babyfish.jimmer.sql.meta

import org.babyfish.jimmer.compat.PlatformClass

interface SqlTypeStrategy {

    fun sqlType(elementType: PlatformClass<*>): String?

    fun arrayTypeSuffix(): String
}
