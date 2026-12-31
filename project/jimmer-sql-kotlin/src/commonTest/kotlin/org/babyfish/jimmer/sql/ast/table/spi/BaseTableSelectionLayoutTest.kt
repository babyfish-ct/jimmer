package org.babyfish.jimmer.sql.ast.table.spi

import kotlin.test.Test
import kotlin.test.assertEquals

class BaseTableSelectionLayoutTest {
    @Test
    fun testLayouts() {
        val single = BaseTableSelectionLayout.of(BaseTableSelectionKind.NON_NULL_TABLE)
        assertEquals(BaseTableSelectionKind.NON_NULL_TABLE, single[0])
        val two = BaseTableSelectionLayout.of(
            BaseTableSelectionKind.NON_NULL_TABLE,
            BaseTableSelectionKind.NULLABLE_EXPRESSION
        )
        assertEquals(BaseTableSelectionKind.NON_NULL_TABLE, two[0])
        assertEquals(BaseTableSelectionKind.NULLABLE_EXPRESSION, two[1])
        val appended = two.append(BaseTableSelectionKind.NON_NULL_EXPRESSION)
        assertEquals(BaseTableSelectionKind.NON_NULL_EXPRESSION, appended[2])
    }
}
