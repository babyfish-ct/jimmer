package org.babyfish.jimmer.meta.impl

import org.babyfish.jimmer.sql.meta.MetaStringResolver

class Utils private constructor() {

    companion object {

        @JvmStatic
        fun defaultViewBasePropName(isList: Boolean, name: String): String? {
            if (!isList && name.length > 2 && !Character.isUpperCase(name[name.length - 3]) && name.endsWith("Id")) {
                return name.substring(0, name.length - 2)
            }
            return null
        }

        @JvmStatic
        fun resolveMetaString(name: String, resolver: MetaStringResolver): String {
            val resolved = resolver.resolve(name)
            if (resolved == null) {
                return name
            }
            if (resolved.isEmpty() && name.isNotEmpty()) {
                throw IllegalStateException(
                    "Illegal class \"${resolver.javaClass.name}\" which implements \"${MetaStringResolver::class.java.name}\", " +
                        "it method `resolve` cannot return empty string"
                )
            }
            return resolved
        }
    }
}
