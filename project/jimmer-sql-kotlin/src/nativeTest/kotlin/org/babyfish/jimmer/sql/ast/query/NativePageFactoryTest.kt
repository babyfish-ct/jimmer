package org.babyfish.jimmer.sql.ast.query

import kotlin.test.Test
import kotlin.test.assertEquals
import org.babyfish.jimmer.Page
import org.babyfish.jimmer.sql.runtime.SqlClientImplementor

private object PageFactoryFakeClient : SqlClientImplementor

private class TestPageSource(
    override val pageIndex: Int,
    override val pageSize: Int
) : PageSource {
    override val orders: List<Order> get() = emptyList()
    override val sqlClient: SqlClientImplementor get() = PageFactoryFakeClient
}

class NativePageFactoryTest {
    @Test
    fun testStandardPageFactory() {
        val factory = PageFactory.standard<Int>()
        val page = factory.create(listOf(1, 2), 25, TestPageSource(0, 10))
        assertEquals(listOf(1, 2), page.rows)
        assertEquals(25, page.totalRowCount)
        assertEquals(3, page.totalPageCount)

        val singlePage = factory.create(emptyList(), 0, TestPageSource(0, Int.MAX_VALUE))
        assertEquals(0, singlePage.totalRowCount)
        assertEquals(1, singlePage.totalPageCount)
        assertEquals(Page(emptyList(), 0, 1), singlePage)
    }
}
