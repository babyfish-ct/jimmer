package org.babyfish.jimmer.sql.kt.common.model

import org.babyfish.jimmer.Draft
import org.babyfish.jimmer.DraftObjects
import org.babyfish.jimmer.kt.hide
import org.babyfish.jimmer.kt.new
import org.babyfish.jimmer.kt.show
import org.babyfish.jimmer.meta.ImmutablePropCategory
import org.babyfish.jimmer.runtime.ImmutableSpi
import org.babyfish.jimmer.sql.kt.common.model.CommonSqlBookDraft as BookDraftAlias
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotSame
import kotlin.test.assertSame
import kotlin.test.assertTrue

class CommonSqlModelTest {

    private fun newStore(
        storeId: Long = 1L,
        storeName: String = "MANNING",
        storeCity: String? = "Greenwich"
    ): CommonSqlBookStore = new(CommonSqlBookStore::class).by {
        this.storeId = storeId
        this.storeName = storeName
        this.storeCity = storeCity
    }

    private fun newBook(
        bookId: Long = 10L,
        bookName: String = "SQL in Action",
        bookEdition: Int = 2,
        bookDescription: String? = "A book",
        bookState: CommonSqlBookState = CommonSqlBookState.ACTIVE,
        store: CommonSqlBookStore? = newStore()
    ): CommonSqlBook = new(CommonSqlBook::class).by {
        this.bookId = bookId
        this.bookName = bookName
        this.bookEdition = bookEdition
        this.bookDescription = bookDescription
        this.bookState = bookState
        this.store = store
    }

    @Test
    fun testEntityDslNestedDraftCopyAndToString() {
        var capturedStoreId: Long? = null
        val book = new(CommonSqlBook::class).by {
            bookId = 10L
            bookName = "SQL in Action"
            bookEdition = 2
            bookState = CommonSqlBookState.ACTIVE
            bookDescription = null
            store().apply {
                storeId = 1L
                storeName = "MANNING"
                storeCity = "Greenwich"
            }
            capturedStoreId = storeId
        }
        assertEquals(10L, book.bookId)
        assertEquals("SQL in Action", book.bookName)
        assertEquals(2, book.bookEdition)
        assertEquals(null, book.bookDescription)
        assertEquals(CommonSqlBookState.ACTIVE, book.bookState)
        assertEquals(1L, book.store?.storeId)
        assertEquals("MANNING", book.store?.storeName)
        assertEquals(1L, capturedStoreId)
        assertFalse(book is Draft)

        val copy = new(CommonSqlBook::class).by(book) {
            bookName += "!"
            bookEdition++
            bookDescription = "changed"
            store().apply {
                storeName += "!"
                storeCity = "London"
            }
        }
        assertEquals("SQL in Action", book.bookName)
        assertEquals(2, book.bookEdition)
        assertEquals(null, book.bookDescription)
        assertEquals("MANNING", book.store?.storeName)
        assertEquals("SQL in Action!", copy.bookName)
        assertEquals(3, copy.bookEdition)
        assertEquals("changed", copy.bookDescription)
        assertEquals("MANNING!", copy.store?.storeName)
        assertEquals("London", copy.store?.storeCity)
        assertNotSame(book, copy)

        val text = book.toString()
        assertTrue(text.contains("\"bookId\":10"))
        assertTrue(text.contains("\"bookName\":\"SQL in Action\""))
        assertTrue(text.contains("\"bookEdition\":2"))
        assertTrue(text.contains("\"bookDescription\":null"))
        assertTrue(text.contains("\"bookState\":\"ACTIVE\""))
        assertTrue(text.contains("\"store\":{\"storeId\":1,\"storeName\":\"MANNING\",\"storeCity\":\"Greenwich\"}"))

        val partial = new(CommonSqlBook::class).by {
            bookId = 11L
            bookName = "partial"
            bookEdition = 1
            bookState = CommonSqlBookState.ACTIVE
        }
        val partialText = partial.toString()
        assertFalse(partialText.contains("\"bookDescription\""))
        assertFalse(partialText.contains("\"store\""))
    }

    @Test
    fun testDraftContextVisibilityAndDraftObjects() {
        var nestedDraft: Any? = null
        val book = new(CommonSqlBook::class).by {
            bookId = 1L
            bookName = "base"
            bookEdition = 1
            bookState = CommonSqlBookState.ACTIVE
            val draft = store()
            nestedDraft = draft
            DraftObjects.set(draft, "storeName", "store")
            assertTrue((draft as org.babyfish.jimmer.runtime.DraftSpi).__isLoaded("storeName"))
            DraftObjects.unload(draft, "storeName")
            assertFalse((draft as org.babyfish.jimmer.runtime.DraftSpi).__isLoaded("storeName"))
            DraftObjects.show(draft, "storeName")
            assertTrue((draft as org.babyfish.jimmer.runtime.DraftSpi).__isVisible("storeName"))
            DraftObjects.hide(draft, "storeName")
            assertFalse((draft as org.babyfish.jimmer.runtime.DraftSpi).__isVisible("storeName"))
            DraftObjects.show(draft, "storeName")
            draft.storeId = 2L
            draft.storeName = "visible"
        }
        assertTrue(nestedDraft is Draft)
        assertEquals("visible", book.store?.storeName)

        val hidden = new(CommonSqlBook::class).by {
            bookId = 2L
            bookName = "hidden"
            bookEdition = 1
            bookState = CommonSqlBookState.ACTIVE
            hide(this, BookDraftAlias::bookName)
        }
        assertEquals("""{"bookId":2,"bookEdition":1,"bookState":"ACTIVE"}""", hidden.toString())
        val shown = new(CommonSqlBook::class).by(hidden) {
            show(this, BookDraftAlias::bookName)
        }
        assertTrue(shown.toString().contains("\"bookName\":\"hidden\""))
        assertEquals("""{"bookId":2,"bookEdition":1,"bookState":"ACTIVE"}""", hidden.toString())
    }

    @Test
    fun testGeneratedEntityMetadata() {
        val store = newStore()
        val book = newBook(store = store)
        val type = (book as ImmutableSpi).__type()
        val storeType = (store as ImmutableSpi).__type()

        assertEquals(
            listOf("bookId", "bookName", "bookEdition", "bookDescription", "bookState", "store"),
            type.props.keys.toList()
        )
        assertTrue(type.isEntity)
        assertSame(type, book.__type())
        assertEquals("bookId", type.idProp.name)
        assertEquals(null, type.versionProp)
        assertEquals(ImmutablePropCategory.SCALAR, type.getProp("bookName").category)
        assertEquals(ImmutablePropCategory.SCALAR, type.getProp("bookDescription").category)
        assertEquals(ImmutablePropCategory.SCALAR, type.getProp("bookState").category)
        assertEquals(ImmutablePropCategory.REFERENCE, type.getProp("store").category)
        assertSame(storeType, type.getProp("store").targetType)
        assertSame(type, type.getProp("bookName").declaringType)
        assertSame(store, book.store)

        assertEquals(listOf("storeId", "storeName", "storeCity"), storeType.props.keys.toList())
        assertEquals("storeId", storeType.idProp.name)
        assertEquals(null, storeType.versionProp)
    }

    @Test
    fun testGeneratedImmutableSpiOperations() {
        val book = newBook(bookDescription = null)
        val spi = book as ImmutableSpi
        assertTrue(spi.__isLoaded("bookId"))
        assertTrue(spi.__isLoaded("bookName"))
        assertTrue(spi.__isLoaded("bookDescription"))
        assertTrue(spi.__isLoaded("store"))
        assertEquals(null, spi.__get("bookDescription"))
        assertEquals("SQL in Action", spi.__get("bookName"))
        assertEquals(10L, spi.__get("bookId"))
        assertTrue(spi.__isVisible("bookName"))
        assertTrue(spi.__equals(book, true))
        assertFalse(spi.__equals(null, false))
        assertEquals(spi.__hashCode(false), book.hashCode())

        val partial = new(CommonSqlBook::class).by {
            bookId = 20L
            bookName = "partial"
            bookEdition = 1
            bookState = CommonSqlBookState.ACTIVE
        }
        val partialSpi = partial as ImmutableSpi
        assertFalse(partialSpi.__isLoaded("bookDescription"))
        assertFalse(partialSpi.__isLoaded("store"))
    }
}
