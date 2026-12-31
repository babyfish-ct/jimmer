package org.babyfish.jimmer.sql.kt.ast.table

import org.babyfish.jimmer.sql.kt.ast.expression.KNonNullExpression

fun interface KWeakJoinFun<S : Any, T : Any> {
    fun KWeakJoinFunContext<S, T>.on(): KNonNullExpression<Boolean>
}

interface KWeakJoinFunContext<S : Any, T : Any> : KWeakJoin.Context<S, T> {
    val source: KNonNullTable<S>
    val target: KNonNullTable<T>
}
