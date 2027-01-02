package org.babyfish.jimmer.sql.kt.ast.query

import kotlin.test.Test
import kotlin.test.assertEquals
import org.babyfish.jimmer.meta.ImmutablePropCategory
import org.babyfish.jimmer.meta.ImmutableType
import org.babyfish.jimmer.meta.NullOrderMode
import org.babyfish.jimmer.sql.ast.query.OrderMode

private class SortDslModel
private class SortDslHolder(val name: String)

class NativeSortDslTest {
    @Test
    fun testAscDescAndPlusAssign() {
        ImmutableType.newBuilder("1", SortDslModel::class)
            .id(0, "id", Int::class)
            .add(1, "name", ImmutablePropCategory.SCALAR, String::class, false)
            .build()
        val dsl = SortDsl<SortDslHolder>()
        dsl.asc(SortDslHolder::name)
        dsl.desc(SortDslHolder::name, NullOrderMode.NULLS_FIRST)
        assertEquals(2, dsl.orders.size)
        assertEquals(OrderMode.ASC, dsl.orders[0].orderMode)
        assertEquals(NullOrderMode.UNSPECIFIED, dsl.orders[0].nullOrderMode)
        assertEquals(OrderMode.DESC, dsl.orders[1].orderMode)
        assertEquals(NullOrderMode.NULLS_FIRST, dsl.orders[1].nullOrderMode)
        val extra = listOf(dsl.orders[0])
        dsl += extra
        assertEquals(3, dsl.orders.size)
    }
}
