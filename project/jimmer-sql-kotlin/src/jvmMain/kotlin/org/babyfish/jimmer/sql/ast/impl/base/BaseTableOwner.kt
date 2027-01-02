package org.babyfish.jimmer.sql.ast.impl.base

import org.babyfish.jimmer.sql.ast.Expression
import org.babyfish.jimmer.sql.ast.embedded.AbstractTypedEmbeddedPropExpression
import org.babyfish.jimmer.sql.ast.impl.AbstractMutableStatementImpl
import org.babyfish.jimmer.sql.ast.impl.AstContext
import org.babyfish.jimmer.sql.ast.impl.table.TableImplementor
import org.babyfish.jimmer.sql.ast.impl.table.TableLikeImplementor
import org.babyfish.jimmer.sql.ast.table.BaseTable
import org.babyfish.jimmer.sql.ast.table.spi.TableLike
import org.babyfish.jimmer.sql.ast.table.spi.TableProxy
import java.util.Collections
import java.util.IdentityHashMap
import java.util.Objects

class BaseTableOwner(baseTable: BaseTable?, index: Int) {

    val baseTable: BaseTableSymbol

    val index: Int

    init {
        val nonNull: BaseTable =
            Objects.requireNonNull<BaseTable>(baseTable, "baseTable cannot be null")
        val unwrapped = BaseTableProxies.unwrap(nonNull)
        this.baseTable = if (unwrapped is BaseTableSymbol) {
            unwrapped
        } else {
            (unwrapped as BaseTableImplementor).toSymbol()
        }
        this.index = index
    }

    fun visitOwnerStatementChain(ctx: AstContext, block: Runnable) {
        visitStatementChain(
            ctx,
            baseTable.query.mutableQuery,
            Collections.newSetFromMap(IdentityHashMap<AbstractMutableStatementImpl, Boolean>()),
            block::run
        )
    }

    override fun equals(o: Any?): Boolean {
        if (o == null || javaClass != o.javaClass) {
            return false
        }
        val that = o as BaseTableOwner
        return index == that.index && baseTable === that.baseTable
    }

    override fun hashCode(): Int {
        var result = System.identityHashCode(baseTable)
        result = 31 * result + Integer.hashCode(index)
        return result
    }

    override fun toString(): String {
        return "BaseTableOwner{index=$index}"
    }

    companion object {

        private fun visitStatementChain(
            ctx: AstContext,
            statement: AbstractMutableStatementImpl,
            visiting: MutableSet<AbstractMutableStatementImpl>,
            block: () -> Unit
        ) {
            if (!visiting.add(statement)) {
                ctx.pushStatement(statement)
                try {
                    block()
                } finally {
                    ctx.popStatement()
                }
                return
            }
            val tableLikeImplementor: TableLikeImplementor<*>? = statement.tableLikeImplementor
            if (tableLikeImplementor is BaseTableImplementor) {
                visitStatementChain(
                    ctx,
                    tableLikeImplementor.query.firstConfigurableQuery().mutableQuery,
                    visiting
                ) {
                    ctx.pushStatement(statement)
                    try {
                        block()
                    } finally {
                        ctx.popStatement()
                    }
                }
            } else {
                ctx.pushStatement(statement)
                try {
                    block()
                } finally {
                    ctx.popStatement()
                }
            }
            visiting.remove(statement)
        }

        @JvmStatic
        fun of(table: TableLike<*>?): BaseTableOwner? {
            if (table is TableProxy<*>) {
                return table.__baseTableOwner()
            }
            if (table is TableImplementor<*>) {
                return table.baseTableOwner
            }
            return null
        }

        @JvmStatic
        fun of(expression: Expression<*>?): BaseTableOwner? {
            if (expression is AbstractTypedEmbeddedPropExpression<*>) {
                return expression.__baseTableOwner()
            }
            if (expression is AbstractBaseTableExpression<*, *>) {
                return expression.baseTableOwner
            }
            return null
        }
    }
}
