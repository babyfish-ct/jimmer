package org.babyfish.jimmer.sql.kt.ast.table

import org.babyfish.jimmer.sql.ast.Predicate
import org.babyfish.jimmer.sql.ast.table.WeakJoin
import org.babyfish.jimmer.sql.ast.table.spi.TableLike
import org.babyfish.jimmer.sql.kt.KSubQueries
import org.babyfish.jimmer.sql.kt.KWildSubQueries
import org.babyfish.jimmer.sql.kt.ast.expression.KNonNullExpression

abstract class KPropsWeakJoin<SP : KPropsLike, TP : KPropsLike> :
    WeakJoin<TableLike<*>, TableLike<*>> {

    open fun on(
        source: SP,
        target: TP
    ): KNonNullExpression<Boolean>? = null

    open fun on(
        source: SP,
        target: TP,
        ctx: Context<SP, TP>
    ): KNonNullExpression<Boolean>? = on(source, target)

    override fun on(source: TableLike<*>, target: TableLike<*>): Predicate =
        throw UnsupportedOperationException(
            "The method with 2 arguments is forbidden"
        )

    interface Context<SP : KPropsLike, TP : KPropsLike> {
        val sourceSubQueries: KSubQueries<SP>
        val sourceWildSubQueries: KWildSubQueries<SP>
        val targetSubQueries: KSubQueries<TP>
        val targetWildSubQueries: KWildSubQueries<TP>
    }
}
