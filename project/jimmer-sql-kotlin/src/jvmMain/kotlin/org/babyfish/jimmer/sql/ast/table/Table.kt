package org.babyfish.jimmer.sql.ast.table

import org.babyfish.jimmer.View
import org.babyfish.jimmer.meta.spi.TableDelegate
import org.babyfish.jimmer.sql.ast.NumericExpression
import org.babyfish.jimmer.sql.ast.Predicate
import org.babyfish.jimmer.sql.ast.Selection
import org.babyfish.jimmer.sql.ast.impl.table.TableTypeProvider
import org.babyfish.jimmer.sql.ast.query.Example
import org.babyfish.jimmer.sql.ast.table.spi.TableLike
import org.babyfish.jimmer.sql.fetcher.Fetcher

actual interface Table<E> : TableLike<E>, TableDelegate<E>, TableTypeProvider, Selection<E>, Props {

    /**
     * Shortcut for `this.id().eq(other.id())`
     */
    fun eq(other: Table<E>): Predicate

    /**
     * QBE
     */
    fun eq(example: Example<E>): Predicate

    /**
     * QBE
     */
    fun eq(example: E): Predicate

    /**
     * QBE
     */
    fun eq(view: View<E>): Predicate

    fun isNull(): Predicate

    fun isNotNull(): Predicate

    fun count(): NumericExpression<Long>

    fun count(distinct: Boolean): NumericExpression<Long>

    fun fetch(fetcher: Fetcher<E>?): Selection<E>

    fun <V : View<E>> fetch(viewType: Class<V>?): Selection<V>

    /**
     * If you must convert table types using the "asTableEx()"
     * function to find corresponding properties in IDE's
     * intelligent suggestions, it likely indicates you are performing
     * table join operations on collection-associated properties, for example:
     *
     * ```
     * BookTable table = BookTable.$;
     * sql
     *     .create(table)
     *     // Table join based on collection association `Book.authors`
     *     .where(table.asTableEx().authors().firstName().eq("Alex"))
     *     select(table)
     *     .execute();
     * ```
     *
     * This usage will lead to data duplication, and whether using
     * SQL-level or application-level approaches, you'll need to handle
     * data distinction yourself. More importantly, this duplication
     * will invalidate the pagination mechanism.
     *
     * In fact, this usage is not recommended, and the purpose of
     * "asTableEx()" is to remind you that you're using a feature
     * that might cause problems. In most cases, sub-queries,
     * especially implicit sub-queries, are more recommended. For example:
     *
     * ```
     * BookTable table = BookTable.$;
     * sql.createQuery(table)
     *     .where(
     *         table.authors(author ->
     *            author.firstName().eq("Alex")
     *         )
     *     )
     *     .select(table)
     *     .execute();
     * ```
     */
    fun asTableEx(): TableEx<E>
}
