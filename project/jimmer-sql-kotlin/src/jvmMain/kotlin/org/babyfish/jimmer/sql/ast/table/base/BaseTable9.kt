package org.babyfish.jimmer.sql.ast.table.base

import org.babyfish.jimmer.sql.JoinType
import org.babyfish.jimmer.sql.ast.Selection
import org.babyfish.jimmer.sql.ast.table.BaseTable
import org.babyfish.jimmer.sql.ast.table.WeakJoin

interface BaseTable9<
    S1 : Selection<*>,
    S2 : Selection<*>,
    S3 : Selection<*>,
    S4 : Selection<*>,
    S5 : Selection<*>,
    S6 : Selection<*>,
    S7 : Selection<*>,
    S8 : Selection<*>,
    S9 : Selection<*>
> : BaseTable {

    val _1: S1

    val _2: S2

    val _3: S3

    val _4: S4

    val _5: S5

    val _6: S6

    val _7: S7

    val _8: S8

    val _9: S9

    fun <TT : BaseTable> weakJoin(
        targetBaseTable: TT,
        weakJoinLambda: WeakJoin<BaseTable9<S1, S2, S3, S4, S5, S6, S7, S8, S9>, TT>
    ): TT = weakJoin(targetBaseTable, JoinType.INNER, weakJoinLambda)

    fun <TT : BaseTable> weakJoin(
        targetBaseTable: TT,
        joinType: JoinType,
        weakJoinLambda: WeakJoin<BaseTable9<S1, S2, S3, S4, S5, S6, S7, S8, S9>, TT>
    ): TT

    fun <TT : BaseTable, WJ : WeakJoin<BaseTable9<S1, S2, S3, S4, S5, S6, S7, S8, S9>, TT>> weakJoin(
        targetBaseTable: TT,
        weakJoinType: Class<WJ>
    ): TT = weakJoin(targetBaseTable, weakJoinType, JoinType.INNER)

    fun <TT : BaseTable, WJ : WeakJoin<BaseTable9<S1, S2, S3, S4, S5, S6, S7, S8, S9>, TT>> weakJoin(
        targetBaseTable: TT,
        weakJoinType: Class<WJ>,
        joinType: JoinType
    ): TT
}
