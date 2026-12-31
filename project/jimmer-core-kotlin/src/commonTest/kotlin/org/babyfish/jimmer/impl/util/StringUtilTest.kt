package org.babyfish.jimmer.impl.util

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class StringUtilTest {

    @Test
    fun testIdentifier() {
        assertEquals("bookStore", StringUtil.identifier("book", "store"))
        assertEquals("bookStore", StringUtil.identifier("book", "Store"))
        assertEquals("book", StringUtil.identifier("", "book", ""))
        assertEquals("bookstore", StringUtil.identifier("BOOK", "STORE"))
        assertEquals("username", StringUtil.identifier("USER", "NAME"))
    }

    @Test
    fun testTypeName() {
        assertEquals("BookStore", StringUtil.typeName("book", "store"))
        assertEquals("BookStore", StringUtil.typeName("book", "Store"))
        assertEquals("Book", StringUtil.typeName("", "book"))
    }

    @Test
    fun testSnake() {
        assertEquals("BOOK_STORE", StringUtil.snake("bookStore", StringUtil.SnakeCase.UPPER))
        assertEquals("book_store", StringUtil.snake("bookStore", StringUtil.SnakeCase.LOWER))
        assertEquals("book_Store", StringUtil.snake("bookStore", StringUtil.SnakeCase.ORIGINAL))
        assertEquals("BOOK_STORE2_NAME", StringUtil.snake("bookStore2Name", StringUtil.SnakeCase.UPPER))
        assertEquals("ORIGINAL", StringUtil.SnakeCase.ORIGINAL.name)
        assertEquals(listOf("ORIGINAL", "LOWER", "UPPER"), StringUtil.SnakeCase.values().map { it.name })
    }

    @Test
    fun testPropName() {
        assertEquals("name", StringUtil.propName("getName", false))
        assertEquals("name", StringUtil.propName("getName", true))
        assertEquals("enabled", StringUtil.propName("isEnabled", true))
        assertNull(StringUtil.propName("isEnabled", false))
        assertNull(StringUtil.propName("getx", false))
        assertNull(StringUtil.propName("get", false))
        assertNull(StringUtil.propName("is", true))
    }

    @Test
    fun testRemoveSuffixes() {
        assertEquals("book", StringUtil.removeSuffixes("bookId", "Id")!!)
        assertEquals("book", StringUtil.removeSuffixes("bookId", "Id", "BookId"))
        assertNull(StringUtil.removeSuffixes("bookId", "BookId"))
        assertEquals("", StringUtil.removeSuffixes("Id", "Id"))
        assertEquals("book", StringUtil.removeSuffixes("bookEntity", "Entity", "Dto"))
        assertNull(StringUtil.removeSuffixes("book", "Id", "Dto"))
        assertEquals("a", StringUtil.removeSuffixes("aLongSuffix", "LongSuffix", "Suffix"))
    }
}
