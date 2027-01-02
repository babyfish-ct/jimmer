package org.babyfish.jimmer.sql.ast.table.spi

import org.babyfish.jimmer.sql.JoinType
import org.babyfish.jimmer.sql.ast.Selection
import org.babyfish.jimmer.sql.ast.impl.base.BaseTableProxies
import org.babyfish.jimmer.sql.ast.impl.base.BaseTableSymbol
import org.babyfish.jimmer.sql.ast.impl.base.BaseTableSymbols
import org.babyfish.jimmer.sql.ast.impl.table.JWeakJoinLambdaFactory
import org.babyfish.jimmer.sql.ast.impl.table.WeakJoinHandle
import org.babyfish.jimmer.sql.ast.impl.table.WeakJoinLambda
import org.babyfish.jimmer.sql.ast.table.BaseTable
import org.babyfish.jimmer.sql.ast.table.WeakJoin

abstract class AbstractTypedBaseTable<B : BaseTable> protected constructor(
    baseTable: BaseTable
) : BaseTable, BaseTableProxy {

    private val baseTable: BaseTable = BaseTableProxies.unwrap(baseTable)

    final override fun __unwrap(): BaseTable = baseTable

    @Suppress("UNCHECKED_CAST")
    protected fun <S : Selection<*>> selection(index: Int): S =
        (baseTable as BaseTableSymbol).selections[index] as S

    fun <TT : BaseTable> weakJoin(
        targetBaseTable: TT,
        weakJoinLambda: WeakJoin<B, TT>
    ): TT = weakJoin(targetBaseTable, JoinType.INNER, weakJoinLambda)

    fun <TT : BaseTable> weakJoin(
        targetBaseTable: TT,
        joinType: JoinType,
        weakJoinLambda: WeakJoin<B, TT>
    ): TT {
        val lambda = JWeakJoinLambdaFactory.get(weakJoinLambda)
        val handle = WeakJoinHandle.of(
            lambda,
            true,
            true,
            cast(weakJoinLambda)
        )
        return joinedTarget(targetBaseTable, joinType, handle)
    }

    fun <TT : BaseTable, WJ : WeakJoin<B, TT>> weakJoin(
        targetBaseTable: TT,
        weakJoinType: Class<WJ>
    ): TT = weakJoin(targetBaseTable, weakJoinType, JoinType.INNER)

    fun <TT : BaseTable, WJ : WeakJoin<B, TT>> weakJoin(
        targetBaseTable: TT,
        weakJoinType: Class<WJ>,
        joinType: JoinType
    ): TT = joinedTarget(
        targetBaseTable,
        joinType,
        WeakJoinHandle.of(weakJoinType)
    )

    @Suppress("UNCHECKED_CAST")
    private fun <TT : BaseTable> joinedTarget(
        targetBaseTable: TT,
        joinType: JoinType,
        handle: WeakJoinHandle
    ): TT {
        val joined = BaseTableSymbols.of(
            BaseTableProxies.unwrap(targetBaseTable) as BaseTableSymbol,
            baseTable,
            handle,
            joinType,
            null
        )
        return BaseTableProxies.wrap<TT>(joined)
    }

    override fun hashCode(): Int = baseTable.hashCode()

    override fun equals(other: Any?): Boolean {
        if (this === other) {
            return true
        }
        if (other !is BaseTableProxy) {
            return false
        }
        return baseTable == other.__unwrap()
    }

    override fun toString(): String =
        "${javaClass.simpleName}($baseTable)"

    companion object {

        @Suppress("UNCHECKED_CAST")
        private fun cast(weakJoin: WeakJoin<*, *>): WeakJoin<TableLike<*>, TableLike<*>> =
            weakJoin as WeakJoin<TableLike<*>, TableLike<*>>
    }
}
