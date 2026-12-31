package org.babyfish.jimmer.sql.ast.query

import kotlin.jvm.JvmStatic
import org.babyfish.jimmer.Page

fun interface PageFactory<E, P> {

    fun create(
        entities: List<E>,
        totalCount: Long,
        source: PageSource
    ): P

    companion object {

        @JvmStatic
        fun <E> standard(): PageFactory<E, Page<E>> =
            PageFactory { rows, totalCount, source ->
                val limit = source.pageSize
                val totalPageCount =
                    if (limit == Int.MAX_VALUE) 1
                    else ((totalCount + limit - 1) / limit).toInt()
                Page(rows, totalCount, totalPageCount.toLong())
            }
    }
}
