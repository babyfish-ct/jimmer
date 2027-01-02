package org.babyfish.jimmer.sql.kt.ast.table

import org.babyfish.jimmer.sql.kt.ast.expression.KNonNullExpression

fun interface KPropsWeakJoinFun<SP : KPropsLike, TP : KPropsLike> {
    fun KPropsWeakJoinFunContext<SP, TP>.on(): KNonNullExpression<Boolean>
}

interface KPropsWeakJoinFunContext<SP : KPropsLike, TP : KPropsLike> :
    KPropsWeakJoin.Context<SP, TP> {
    val source: SP
    val target: TP
}
