package org.babyfish.jimmer.kt

import org.babyfish.jimmer.ImmutableObjects
import org.babyfish.jimmer.Input
import org.babyfish.jimmer.kt.model.Book
import org.babyfish.jimmer.kt.model.BookDraft
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotSame
import kotlin.test.assertTrue

class NativeCoreContractTest {

    @Test
    fun testMergeDeepCloneAndKtAccessors() {
        val a = Book {
            name = "book"
            edition = 1
        }
        val b = Book {
            store().name = "store"
        }
        val merged = ImmutableObjects.merge(a, b)
        assertEquals("book", merged.name)
        assertEquals(1, merged.edition)
        assertEquals("store", merged.store!!.name)
        assertTrue(ImmutableObjects.isLoaded(merged, "name"))
        assertFalse(ImmutableObjects.isLoaded(merged, "createdTime"))
        assertEquals("book", ImmutableObjects.get(merged, "name"))
        assertTrue(ImmutableObjects.isLoaded(merged, "name"))

        val clone = deepClone(a)
        assertNotSame(a, clone)
        assertEquals("book", clone.name)
        assertEquals(1, clone.edition)
        assertFalse(ImmutableObjects.isLoaded(clone, "store"))
        assertEquals("book", toLonely(a).name)
    }

    @Test
    fun testInputToMergedEntity() {
        val input1 = object : Input<Book> {
            override fun toEntity(): Book = Book {
                name = "input"
            }
        }
        val input2 = object : Input<Book> {
            override fun toEntity(): Book = Book {
                edition = 3
            }
        }
        val merged = Input.toMergedEntity(input1, input2)
        assertEquals("input", merged.name)
        assertEquals(3, merged.edition)
    }

    @Test
    fun testEmptyStringToNullAndLonely() {
        val emptyString = Book {
            name = ""
            edition = 1
        }
        val normalized = ImmutableObjects.emptyStringToNull(emptyString)
        assertEquals("", normalized.name)
        assertTrue(ImmutableObjects.isLonely(emptyString))
    }
}
