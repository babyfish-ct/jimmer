package org.babyfish.jimmer.sql.kt.ast.table

import org.babyfish.jimmer.sql.ast.Predicate
import org.babyfish.jimmer.sql.ast.table.Table
import org.babyfish.jimmer.sql.ast.table.WeakJoin
import org.babyfish.jimmer.sql.kt.KSubQueries
import org.babyfish.jimmer.sql.kt.KWildSubQueries
import org.babyfish.jimmer.sql.kt.ast.expression.KNonNullExpression

abstract class KWeakJoin<S : Any, T : Any> : WeakJoin<Table<S>, Table<T>> {

    open fun on(
        source: KNonNullTable<S>,
        target: KNonNullTable<T>
    ): KNonNullExpression<Boolean>? = null

    open fun on(
        source: KNonNullTable<S>,
        target: KNonNullTable<T>,
        ctx: Context<S, T>
    ): KNonNullExpression<Boolean>? = on(source, target)

    override fun on(source: Table<S>, target: Table<T>): Predicate =
        throw UnsupportedOperationException(
            "The method with 2 arguments is forbidden"
        )

    interface Context<S : Any, T : Any> {
        val sourceSubQueries: KSubQueries<KNonNullTableEx<S>>
        val sourceWildSubQueries: KWildSubQueries<KNonNullTableEx<S>>
        val targetSubQueries: KSubQueries<KNonNullTableEx<T>>
        val targetWildSubQueries: KWildSubQueries<KNonNullTableEx<T>>
    }
}
