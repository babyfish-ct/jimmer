package org.babyfish.jimmer.sql.ast.impl.associated

import org.babyfish.jimmer.sql.ast.Predicate
import org.babyfish.jimmer.sql.ast.impl.AbstractMutableStatementImpl
import org.babyfish.jimmer.sql.ast.impl.table.RootTableResolver
import org.babyfish.jimmer.sql.ast.impl.table.TableImplementor

interface VirtualPredicate : Predicate {

    fun getTableImplementor(resolver: RootTableResolver): TableImplementor<*>

    fun getSubKey(): Any

    fun toFinalPredicate(
        parent: AbstractMutableStatementImpl,
        blocks: MutableList<VirtualPredicate>,
        op: Op
    ): Predicate?

    enum class Op {
        AND, OR
    }
}
