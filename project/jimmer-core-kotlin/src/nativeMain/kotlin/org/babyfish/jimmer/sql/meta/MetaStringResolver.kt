package org.babyfish.jimmer.sql.meta

actual fun interface MetaStringResolver {

    actual fun resolve(value: String): String?

    actual companion object {
        actual val NO_OP: MetaStringResolver = MetaStringResolver { it }
    }
}
