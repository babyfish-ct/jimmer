package org.babyfish.jimmer.sql.kt.ast.query

import org.babyfish.jimmer.sql.runtime.SqlConnection

import org.babyfish.jimmer.sql.kt.ast.KSelectionExecutable

interface KTypedRootQuery<R> : KSelectionExecutable<R> {

    infix fun union(other: KTypedRootQuery<R>): KTypedRootQuery<R>

    infix fun unionAll(other: KTypedRootQuery<R>): KTypedRootQuery<R>

    infix operator fun minus(other: KTypedRootQuery<R>): KTypedRootQuery<R>

    infix fun intersect(other: KTypedRootQuery<R>): KTypedRootQuery<R>

    fun fetchOne(con: SqlConnection? = null): R

    fun fetchOneOrNull(con: SqlConnection? = null): R?

    fun fetchFirst(con: SqlConnection? = null): R

    fun fetchFirstOrNull(con: SqlConnection? = null): R?

    fun <X> map(con: SqlConnection? = null, mapper: (R) -> X): List<X>

    fun forEach(
        con: SqlConnection? = null,
        batchSize: Int = -1,
        block: (R) -> Unit
    )
}
