package org.babyfish.jimmer.sql

import org.babyfish.jimmer.meta.ImmutableProp
import org.babyfish.jimmer.meta.ImmutableType
import org.babyfish.jimmer.sql.ast.PropExpression
import org.babyfish.jimmer.sql.ast.impl.AbstractMutableStatementImpl
import org.babyfish.jimmer.sql.ast.impl.PropExpressionImpl
import org.babyfish.jimmer.sql.ast.impl.table.StatementContext
import org.babyfish.jimmer.sql.ast.impl.table.TableImplementor
import org.babyfish.jimmer.sql.ast.impl.table.TableProxies
import org.babyfish.jimmer.sql.ast.table.Table
import org.babyfish.jimmer.sql.runtime.ExecutionPurpose
import java.util.function.Function

class ImmutableProps private constructor() {

    companion object {

        @Suppress("UNCHECKED_CAST")
        @JvmStatic
        fun <T : Table<*>> get(
            tableType: Class<T>,
            block: Function<T, PropExpression<*>>
        ): ImmutableProp {
            val tableImpl = TableImplementor.create(
                null,
                ImmutableType.get(tableType)
            )
            val table: T = TableProxies.wrap(tableImpl)
            val propExpr = block.apply(table) as PropExpressionImpl<*>?
            if (propExpr == null) {
                throw IllegalStateException(
                    "The lambda expression of ImmutableProps.get cannot return null"
                )
            }
            if (propExpr.table !== tableImpl) {
                throw IllegalStateException(
                    "The lambda expression of ImmutableProps.get must return an expression bases on its argument"
                )
            }
            return propExpr.prop
        }

        @JvmStatic
        fun <ST : Table<*>> join(
            sourceTableType: Class<ST>,
            block: Function<ST, out Table<*>>
        ): ImmutableProp {
            val tableImpl = TableImplementor.create(
                FakeStatement(ImmutableType.get(sourceTableType)),
                ImmutableType.get(sourceTableType)
            )
            val table: ST = TableProxies.wrap(tableImpl)
            val joinedTable = block.apply(table)
            if (joinedTable == null) {
                throw IllegalStateException(
                    "The lambda expression of ImmutableProps.join cannot return null"
                )
            }
            val joinedTableImpl = TableProxies.resolve(joinedTable, null)
            if (joinedTableImpl.parent !== tableImpl) {
                throw IllegalStateException(
                    "The lambda expression of ImmutableProps.join must return an child table bases on its argument"
                )
            }
            if (joinedTableImpl.isInverse) {
                val opposite = joinedTableImpl.joinProp!!.opposite
                    ?: throw AssertionError("Internal bug: Cannot get opposite property for inverse join")
                return opposite
            }
            val joinProp = joinedTableImpl.joinProp
                ?: throw IllegalArgumentException("The lambda does not returns table base on association property")
            return joinProp
        }
    }

    private class FakeStatement(type: ImmutableType) : AbstractMutableStatementImpl(null, type) {

        private val ctx = StatementContext(ExecutionPurpose.QUERY)

        override val parent: AbstractMutableStatementImpl?
            get() = null

        override val context: StatementContext
            get() = ctx
    }
}
