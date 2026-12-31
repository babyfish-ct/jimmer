package org.babyfish.jimmer.sql.ast.impl.query

import org.babyfish.jimmer.sql.ast.query.TypedRootQuery

interface TypedRootQueryImplementor<R> : TypedRootQuery<R>, TypedQueryImplementor {

    fun getForUpdate(): ForUpdate?

    fun withLimit(limit: Int): TypedRootQuery<R>
}
