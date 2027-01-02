package org.babyfish.jimmer.kt.common

import org.babyfish.jimmer.evaluation.Evaluators
import org.babyfish.jimmer.kt.common.model.CommonBook
import org.babyfish.jimmer.kt.common.model.addBy
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class CommonEvaluationTest {

    @Test
    fun testEvaluationWalksLoadedScalarsAndNestedAssociations() {
        val book = CommonBook {
            name = "SQL in Action"
            edition = 1
            store().name = "MANNING"
            authors().addBy { firstName = "Jim" }
            authors().addBy { firstName = "Kate" }
        }

        val visited = mutableListOf<Pair<String, Any?>>()
        val count = Evaluators.evaluate(book, 0) { acc, path ->
            if (path.isLoaded) {
                visited += path.toString() to path.value
            }
            acc + 1
        }
        assertTrue(count > 0)
        assertTrue(visited.contains("<root>.name" to "SQL in Action"))
        assertTrue(visited.contains("<root>.edition" to 1))
        assertTrue(visited.contains("<root>.store" to book.store))
        assertTrue(visited.contains("<root>.store.name" to "MANNING"))
        assertTrue(visited.contains("<root>.authors" to book.authors))
        assertTrue(visited.contains("<root>.authors[0].firstName" to "Jim"))
        assertTrue(visited.contains("<root>.authors[1].firstName" to "Kate"))
        assertFalse(visited.any { it.first == "<root>.createdTime" })
    }

    @Test
    fun testEvaluationVisitsUnloadedPropertiesWithoutReadingValue() {
        val book = CommonBook {
            name = "Only name"
        }
        val unloaded = linkedMapOf<String, Boolean>()
        Evaluators.evaluate(book, Unit) { _, path ->
            if (!path.isLoaded) {
                unloaded[path.toString()] = path.isLoaded
                assertEquals(null, path.value)
            }
        }
        assertTrue(unloaded.containsKey("<root>.edition"))
        assertTrue(unloaded.containsKey("<root>.createdTime"))
        assertTrue(unloaded.containsKey("<root>.store"))
        assertTrue(unloaded.containsKey("<root>.authors"))
        assertFalse(unloaded.containsKey("<root>.name"))
    }

    @Test
    fun testEvaluationRejectsNonImmutableArgument() {
        assertFailsWith<IllegalArgumentException> {
            Evaluators.evaluate("not-immutable", 0) { base, _ -> base }
        }
    }
}
