package org.babyfish.jimmer.sql.meta

actual fun interface MetaStringResolver {

    actual fun resolve(value: String): String?

    actual companion object {

        @JvmField
        actual val NO_OP: MetaStringResolver = MetaStringResolver { it }
    }
}
