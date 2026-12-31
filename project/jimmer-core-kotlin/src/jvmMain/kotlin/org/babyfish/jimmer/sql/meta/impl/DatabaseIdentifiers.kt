package org.babyfish.jimmer.sql.meta.impl

actual object DatabaseIdentifiers {

    @JvmStatic
    actual fun comparableIdentifier(identifier: String): String {
        var cut = false
        if (identifier.startsWith("`") && identifier.endsWith("`") && identifier.length > 2) {
            cut = true
        } else if (identifier.startsWith("\"") && identifier.endsWith("\"") && identifier.length > 2) {
            cut = true
        } else if (identifier.startsWith("[") && identifier.endsWith("]")) {
            cut = true
        }
        return (if (cut) identifier.substring(1, identifier.length - 1) else identifier).uppercase(java.util.Locale.getDefault())
    }

    @JvmStatic
    actual fun rawIdentifier(identifier: String): String {
        if (identifier.startsWith("`") && identifier.endsWith("`") && identifier.length > 2) {
            return identifier.substring(1, identifier.length - 1)
        } else if (identifier.startsWith("\"") && identifier.endsWith("\"") && identifier.length > 2) {
            return identifier.substring(1, identifier.length - 1)
        } else if (identifier.startsWith("[") && identifier.endsWith("]")) {
            return identifier.substring(1, identifier.length - 1)
        }
        return identifier
    }
}
