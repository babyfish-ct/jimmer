package org.babyfish.jimmer.sql.ast.query

import org.babyfish.jimmer.Page
import org.babyfish.jimmer.sql.ast.impl.query.PageSource

@FunctionalInterface
fun interface PageFactory<E, P> {

    fun create(
        entities: List<@JvmSuppressWildcards E>,
        totalCount: Long,
        source: PageSource
    ): P

    companion object {

        @JvmStatic
        fun <E> standard(): PageFactory<E, Page<E>> =
            PageFactory { rows, totalCount, source ->
                val limit = source.pageSize
                val totalPageCount = if (limit == Int.MAX_VALUE) 1 else ((totalCount + limit - 1) / limit).toInt()
                Page(
                    rows,
                    totalCount,
                    totalPageCount.toLong()
                )
            }
    }
}
