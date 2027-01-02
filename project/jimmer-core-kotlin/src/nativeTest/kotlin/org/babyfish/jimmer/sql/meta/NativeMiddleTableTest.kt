package org.babyfish.jimmer.sql.meta

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertSame
import org.babyfish.jimmer.compat.platformClassOf

class NativeMiddleTableTest {

    private fun table(
        sourcePrevented: Boolean = false,
        sourceCascade: Boolean = false,
        targetPrevented: Boolean = false,
        targetCascade: Boolean = false
    ) = MiddleTable(
        "book_author",
        SingleColumn("book_id", true, null, null),
        SingleColumn("author_id", true, null, null),
        false,
        sourcePrevented,
        targetPrevented,
        sourceCascade,
        targetCascade,
        false,
        null,
        null
    )

    @Test
    fun testInverseAndEquality() {
        val table = table()
        assertEquals(table, table.inverse.inverse)
        assertEquals("book_author", table.inverse.tableName)
        assertEquals(table, table())
        assertEquals(table.hashCode(), table().hashCode())
        assertEquals(false, table == table.inverse)
        assertEquals(true, table.toString().contains("book_author"))
    }

    @Test
    fun testValidation() {
        assertFailsWith<IllegalArgumentException> {
            table(sourcePrevented = true, sourceCascade = true)
        }
        assertFailsWith<IllegalArgumentException> {
            table(targetPrevented = true, targetCascade = true)
        }
        val filter = JoinTableFilterInfo("deleted", platformClassOf(Boolean::class), listOf(0, 1))
        val withFilter = MiddleTable(
            "t", SingleColumn("a", true, null, null), SingleColumn("b", true, null, null), false,
            false, false, false, false, true, null, filter
        )
        assertEquals(filter, withFilter.filterInfo)
        assertEquals(filter, JoinTableFilterInfo("deleted", platformClassOf(Boolean::class), listOf(0, 1)))
        assertEquals(filter.hashCode(), JoinTableFilterInfo("deleted", platformClassOf(Boolean::class), listOf(0, 1)).hashCode())
    }
}
