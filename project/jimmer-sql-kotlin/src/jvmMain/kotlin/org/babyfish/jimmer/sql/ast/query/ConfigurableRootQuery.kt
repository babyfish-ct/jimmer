package org.babyfish.jimmer.sql.ast.query

import org.babyfish.jimmer.Page
import org.babyfish.jimmer.Slice
import org.babyfish.jimmer.lang.NewChain
import org.babyfish.jimmer.sql.ast.Expression
import org.babyfish.jimmer.sql.ast.table.spi.TableLike
import java.sql.Connection
import java.util.function.BiFunction

interface ConfigurableRootQuery<T : TableLike<*>, R> : TypedRootQuery<R> {

    /**
     * Ignore the sorting and pagination settings of the current query,
     * query the total number of data before pagination
     *
     * In general, users do not need to directly use this method,
     * but call the [fetchPage] method instead
     *
     * @return Total row count before pagination
     */
    fun fetchUnlimitedCount(): Long = fetchUnlimitedCount(null)

    /**
     * Ignore the sorting and pagination settings of the current query,
     * query the total number of data before pagination
     *
     * In general, users do not need to directly use this method,
     * but call the `fetchPage(int, int, Connection)` method instead
     *
     * @return Total row count before pagination
     */
    fun fetchUnlimitedCount(con: Connection?): Long =
        reselect { q, _ -> q.select(Expression.rowCount()) }
            .withoutSortingAndPaging()
            .execute(con)
            .get(0)

    fun exists(): Boolean = exists(null)

    fun exists(con: Connection?): Boolean =
        !limit(1, 0L)
            .reselect { q, _ -> q.select(Expression.constant(1)) }
            .execute(con)
            .isEmpty()

    fun <P> fetchPage(pageIndex: Int, pageSize: Int, pageFactory: PageFactory<R, P>): P =
        fetchPage(pageIndex, pageSize, null, pageFactory)

    fun <P> fetchPage(pageIndex: Int, pageSize: Int, con: Connection?, pageFactory: PageFactory<R, P>): P

    fun fetchPage(pageIndex: Int, pageSize: Int): Page<R> =
        fetchPage(pageIndex, pageSize, null, PageFactory.standard())

    fun fetchPage(pageIndex: Int, pageSize: Int, con: Connection?): Page<R> =
        fetchPage(pageIndex, pageSize, con, PageFactory.standard())

    fun fetchSlice(limit: Int, offset: Int, con: Connection?): Slice<R>

    fun fetchSlice(limit: Int, offset: Int): Slice<R> = fetchSlice(limit, offset, null)

    @NewChain
    fun <X> reselect(
        block: BiFunction<MutableRootQuery<T>, T, ConfigurableRootQuery<T, X>>
    ): ConfigurableRootQuery<T, X>

    @NewChain
    fun distinct(): ConfigurableRootQuery<T, R>

    @NewChain
    fun limit(limit: Int): ConfigurableRootQuery<T, R>

    @NewChain
    fun offset(offset: Long): ConfigurableRootQuery<T, R>

    @NewChain
    fun limit(limit: Int, offset: Long): ConfigurableRootQuery<T, R>

    @NewChain
    fun withoutSortingAndPaging(): ConfigurableRootQuery<T, R>

    /**
     * @return If the original query does not have `order by` clause, returns null
     */
    @NewChain
    fun reverseSorting(): ConfigurableRootQuery<T, R>?

    @NewChain
    fun setReverseSortOptimizationEnabled(enabled: Boolean): ConfigurableRootQuery<T, R>

    @NewChain
    fun forUpdate(): ConfigurableRootQuery<T, R> = forUpdate(true)

    @NewChain
    fun forUpdate(forUpdate: Boolean): ConfigurableRootQuery<T, R>

    @NewChain
    fun forUpdate(lockMode: LockMode, lockWait: LockWait): ConfigurableRootQuery<T, R>

    /**
     * Set the hint
     * @param hint Optional hint, both **&#47;*+ sth *&#47;** and **sth** are OK.
     * @return A new query object
     */
    @NewChain
    fun hint(hint: String?): ConfigurableRootQuery<T, R>
}
