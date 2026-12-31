package org.babyfish.jimmer.sql.ast.query

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import org.babyfish.jimmer.meta.NullOrderMode

class NativeOrderParsingTest {
    @Test
    fun testParseCodes() {
        val result = Order.makeCustomOrders(
            { path, mode, nullOrderMode -> "$path:$mode:$nullOrderMode" },
            "name asc, parent.name desc nulls last; edition desc",
            "region.segment.size nulls first"
        )
        assertEquals(
            listOf(
                "name:ASC:UNSPECIFIED",
                "parent.name:DESC:NULLS_LAST",
                "edition:DESC:UNSPECIFIED",
                "region.segment.size:ASC:NULLS_FIRST"
            ),
            result
        )
    }

    @Test
    fun testInvalidCode() {
        assertFailsWith<IllegalArgumentException> {
            Order.makeCustomOrders({ p, m, n -> "$p:$m:$n" }, "name sideways")
        }
        assertFailsWith<IllegalArgumentException> {
            Order.makeCustomOrders({ p, m, n -> "$p:$m:$n" }, "name nulls")
        }
    }
}
