package org.babyfish.jimmer.sql.ast.table

import org.babyfish.jimmer.View
import org.babyfish.jimmer.meta.spi.TableDelegate
import org.babyfish.jimmer.sql.ast.NumericExpression
import org.babyfish.jimmer.sql.ast.Predicate
import org.babyfish.jimmer.sql.ast.Selection
import org.babyfish.jimmer.sql.ast.impl.table.TableTypeProvider
import org.babyfish.jimmer.sql.ast.table.spi.TableLike
import org.babyfish.jimmer.sql.compat.PlatformClass
import org.babyfish.jimmer.sql.fetcher.Fetcher

actual interface Table<E> : TableLike<E>, TableDelegate<E>, TableTypeProvider, Selection<E>, Props {

    fun eq(other: Table<E>): Predicate

    fun isNull(): Predicate

    fun isNotNull(): Predicate

    fun count(): NumericExpression<Long>

    fun count(distinct: Boolean): NumericExpression<Long>

    fun fetch(fetcher: Fetcher<E>?): Selection<E>

    fun <V : View<E>> fetch(viewType: PlatformClass<V>?): Selection<V>

    fun asTableEx(): TableEx<E>
}
