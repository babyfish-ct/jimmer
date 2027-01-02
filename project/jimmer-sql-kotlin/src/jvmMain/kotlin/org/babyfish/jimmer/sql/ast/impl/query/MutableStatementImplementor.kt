package org.babyfish.jimmer.sql.ast.impl.query

import org.babyfish.jimmer.sql.ast.impl.AstContext

interface MutableStatementImplementor {

    fun hasVirtualPredicate(): Boolean

    fun resolveVirtualPredicate(ctx: AstContext)
}
