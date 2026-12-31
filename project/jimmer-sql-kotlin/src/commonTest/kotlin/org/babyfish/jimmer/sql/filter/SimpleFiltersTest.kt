package org.babyfish.jimmer.sql.filter

import org.babyfish.jimmer.sql.ast.table.Props
import org.babyfish.jimmer.compat.platformClassOf
import kotlin.test.Test
import kotlin.test.assertNull
import kotlin.test.assertSame

class SimpleFiltersTest {

    private val filter = object : Filter<Props> {
        override fun filter(args: FilterArgs<Props>?) {}
    }

    @Test
    fun testJClassRegistration() {
        val filters = SimpleFilters().register(platformClassOf(String::class), filter)
        assertSame(filter, filters.getFilter(platformClassOf(String::class)))
        assertSame(filter, filters.getFilter(platformClassOf(String::class), false))
        assertNull(filters.getFilter(platformClassOf(String::class), true))
        assertNull(filters.getFilter(platformClassOf(Int::class)))
        assertNull(filters.getParameterMapRef(platformClassOf(String::class)))
    }
}
