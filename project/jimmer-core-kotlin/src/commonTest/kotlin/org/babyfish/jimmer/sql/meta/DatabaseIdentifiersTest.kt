package org.babyfish.jimmer.sql.meta

import org.babyfish.jimmer.meta.impl.Utils
import org.babyfish.jimmer.sql.meta.impl.DatabaseIdentifiers
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith

class DatabaseIdentifiersTest {

    @Test
    fun testComparableIdentifier() {
        assertEquals("BOOK_ID", DatabaseIdentifiers.comparableIdentifier("book_id"))
        assertEquals("BOOK_ID", DatabaseIdentifiers.comparableIdentifier("`book_id`"))
        assertEquals("BOOK_ID", DatabaseIdentifiers.comparableIdentifier("\"book_id\""))
        assertEquals("BOOK_ID", DatabaseIdentifiers.comparableIdentifier("[book_id]"))
    }

    @Test
    fun testRawIdentifier() {
        assertEquals("book_id", DatabaseIdentifiers.rawIdentifier("book_id"))
        assertEquals("book_id", DatabaseIdentifiers.rawIdentifier("`book_id`"))
        assertEquals("book_id", DatabaseIdentifiers.rawIdentifier("\"book_id\""))
        assertEquals("book_id", DatabaseIdentifiers.rawIdentifier("[book_id]"))
    }

    @Test
    fun testUtils() {
        assertEquals("book", Utils.defaultViewBasePropName(false, "bookId"))
        assertEquals(null, Utils.defaultViewBasePropName(true, "bookId"))
        assertEquals(null, Utils.defaultViewBasePropName(false, "bookID"))
        assertEquals(null, Utils.defaultViewBasePropName(false, "id"))

        assertEquals("BOOK", Utils.resolveMetaString("book", MetaStringResolver { it.uppercase() }))
        assertEquals("book", Utils.resolveMetaString("book", MetaStringResolver { null }))
        assertFailsWith<IllegalStateException> {
            Utils.resolveMetaString("book", MetaStringResolver { "" })
        }
    }
}
