package org.babyfish.jimmer.meta.impl

import org.babyfish.jimmer.sql.meta.MetaStringResolver

expect object Utils {
    fun defaultViewBasePropName(isList: Boolean, name: String): String?

    fun resolveMetaString(name: String, resolver: MetaStringResolver): String
}
