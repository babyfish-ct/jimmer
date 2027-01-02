package org.babyfish.jimmer.sql

import kotlin.test.Test
import kotlin.test.assertTrue

private class AnnotatedEntity {
    @JoinColumn(name = "a_id")
    @JoinColumns([JoinColumn(name = "b_id")])
    @JoinTable(name = "a_b")
    @ManyToMany(mappedBy = "a")
    @OneToMany(mappedBy = "a")
    @Key
    @Keys([Key(), Key(group = "g")])
    @OrderedProp("name", desc = true)
    @PropOverride(prop = "a.b", columnName = "b_col")
    @PropOverrides([PropOverride(prop = "x.y", columnName = "y_col")])
    val property: String = "value"
}

class NativeAnnotationsTest {
    @Test
    fun testSqlAnnotationsAreAvailableOnNative() {
        val entity = AnnotatedEntity()
        assertTrue(entity.property.isNotEmpty())
    }
}
