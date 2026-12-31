package org.babyfish.jimmer.sql.meta

@FunctionalInterface
fun interface MetaStringResolver {

    fun resolve(value: String): String?

    companion object {

        @JvmField
        val NO_OP: MetaStringResolver = MetaStringResolver { it }
    }
}
