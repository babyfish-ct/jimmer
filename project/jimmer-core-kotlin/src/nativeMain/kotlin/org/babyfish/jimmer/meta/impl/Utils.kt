package org.babyfish.jimmer.meta.impl

import org.babyfish.jimmer.sql.meta.MetaStringResolver

actual object Utils {
    actual fun defaultViewBasePropName(isList: Boolean, name: String): String? {
        if (!isList && name.length > 2 && !name[name.length - 3].isUpperCase() && name.endsWith("Id")) {
            return name.substring(0, name.length - 2)
        }
        return null
    }

    actual fun resolveMetaString(name: String, resolver: MetaStringResolver): String {
        val resolved = resolver.resolve(name)
        if (resolved == null) return name
        if (resolved.isEmpty() && name.isNotEmpty()) {
            throw IllegalStateException(
                "Illegal class \"${resolver::class.qualifiedName}\" which implements \"${MetaStringResolver::class.qualifiedName}\", " +
                    "it method `resolve` cannot return empty string"
            )
        }
        return resolved
    }
}
