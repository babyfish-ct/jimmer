package org.babyfish.jimmer.sql.meta

expect fun interface MetaStringResolver {

    fun resolve(value: String): String?

    companion object {
        val NO_OP: MetaStringResolver
    }
}
