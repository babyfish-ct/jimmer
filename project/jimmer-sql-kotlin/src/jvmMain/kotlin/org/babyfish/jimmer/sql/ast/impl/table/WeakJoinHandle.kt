package org.babyfish.jimmer.sql.ast.impl.table

import org.babyfish.jimmer.meta.ImmutableType
import org.babyfish.jimmer.sql.ast.Predicate
import org.babyfish.jimmer.sql.ast.impl.AbstractMutableStatementImpl
import org.babyfish.jimmer.sql.ast.table.BaseTable
import org.babyfish.jimmer.sql.ast.table.WeakJoin
import org.babyfish.jimmer.sql.ast.table.spi.TableLike

interface WeakJoinHandle {

    fun createPredicate(
        source: TableLike<*>,
        target: TableLike<*>,
        statement: AbstractMutableStatementImpl
    ): Predicate?

    val weakJoinType: Class<out WeakJoin<*, *>>

    interface EntityTableHandle : WeakJoinHandle {

        val sourceType: ImmutableType

        val targetType: ImmutableType
    }

    interface BaseTableHandle : WeakJoinHandle

    companion object {

        @JvmStatic
        fun of(weakJoinType: Class<out WeakJoin<*, *>>): WeakJoinHandle =
            WeakJoinHandleImpl.get(weakJoinType)

        @JvmStatic
        fun of(
            lambda: WeakJoinLambda,
            hasSourceWrapper: Boolean,
            hasTargetWrapper: Boolean,
            weakJoin: WeakJoin<TableLike<*>, TableLike<*>>
        ): WeakJoinHandle {
            if (BaseTable::class.java.isAssignableFrom(lambda.targetType)) {
                return WeakJoinHandleImpl.BaseTableHandleImpl(lambda, weakJoin)
            }
            val symbolBaseTableType = WeakJoinHandleImpl.K_BASE_TABLE_TYPE_SYMBOL
            if (symbolBaseTableType != null &&
                symbolBaseTableType.isAssignableFrom(lambda.targetType)
            ) {
                return WeakJoinHandleImpl.BaseTableHandleImpl(lambda, weakJoin)
            }
            return WeakJoinHandleImpl.EntityTableHandleImpl(
                lambda,
                hasSourceWrapper,
                hasTargetWrapper,
                weakJoin
            )
        }
    }
}
