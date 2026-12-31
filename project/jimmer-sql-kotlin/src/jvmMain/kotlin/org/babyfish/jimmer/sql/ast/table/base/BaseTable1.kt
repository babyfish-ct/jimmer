package org.babyfish.jimmer.sql.ast.table.base

import org.babyfish.jimmer.sql.JoinType
import org.babyfish.jimmer.sql.ast.Selection
import org.babyfish.jimmer.sql.ast.table.BaseTable
import org.babyfish.jimmer.sql.ast.table.WeakJoin

interface BaseTable1<S1 : Selection<*>> : BaseTable {

    val _1: S1

    fun <TT : BaseTable> weakJoin(
        targetBaseTable: TT,
        weakJoinLambda: WeakJoin<BaseTable1<S1>, TT>
    ): TT = weakJoin(targetBaseTable, JoinType.INNER, weakJoinLambda)

    fun <TT : BaseTable> weakJoin(
        targetBaseTable: TT,
        joinType: JoinType,
        weakJoinLambda: WeakJoin<BaseTable1<S1>, TT>
    ): TT

    fun <TT : BaseTable, WJ : WeakJoin<BaseTable1<S1>, TT>> weakJoin(
        targetBaseTable: TT,
        weakJoinType: Class<WJ>
    ): TT = weakJoin(targetBaseTable, weakJoinType, JoinType.INNER)

    fun <TT : BaseTable, WJ : WeakJoin<BaseTable1<S1>, TT>> weakJoin(
        targetBaseTable: TT,
        weakJoinType: Class<WJ>,
        joinType: JoinType
    ): TT
}
