package org.babyfish.jimmer.sql.kt.common.model

import org.babyfish.jimmer.kt.new
import org.babyfish.jimmer.meta.ImmutablePropCategory
import org.babyfish.jimmer.meta.TypedProp
import org.babyfish.jimmer.runtime.ImmutableSpi
import org.babyfish.jimmer.sql.compat.platformClassOf
import org.babyfish.jimmer.sql.fetcher.Fetchers
import org.babyfish.jimmer.sql.kt.fetcher.newFetcher
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertSame
import kotlin.test.assertTrue

class CommonSqlPropsAndFetcherTest {

    private fun book(): CommonSqlBook = new(CommonSqlBook::class).by {
        bookId = 1L
        bookName = "book"
        bookEdition = 2
        bookState = CommonSqlBookState.ACTIVE
    }

    private fun store(): CommonSqlBookStore = new(CommonSqlBookStore::class).by {
        storeId = 3L
        storeName = "store"
    }

    @Test
    fun testGeneratedTypedProps() {
        val book = book()
        val bookType = (book as ImmutableSpi).__type()
        val storeType = (store() as ImmutableSpi).__type()

        assertEquals("bookId", CommonSqlBookProps.BOOK_ID.unwrap().name)
        assertEquals("bookName", CommonSqlBookProps.BOOK_NAME.unwrap().name)
        assertEquals("bookEdition", CommonSqlBookProps.BOOK_EDITION.unwrap().name)
        assertEquals("bookDescription", CommonSqlBookProps.BOOK_DESCRIPTION.unwrap().name)
        assertEquals("bookState", CommonSqlBookProps.BOOK_STATE.unwrap().name)
        assertEquals("store", CommonSqlBookProps.STORE.unwrap().name)
        assertSame(bookType.getProp("bookName"), CommonSqlBookProps.BOOK_NAME.unwrap())
        assertSame(bookType.getProp("store"), CommonSqlBookProps.STORE.unwrap())
        assertEquals(ImmutablePropCategory.REFERENCE, CommonSqlBookProps.STORE.unwrap().category)
        assertSame(storeType, CommonSqlBookProps.STORE.unwrap().targetType)
        assertEquals("storeName", CommonSqlBookStoreProps.STORE_NAME.unwrap().name)
        assertEquals("storeCity", CommonSqlBookStoreProps.STORE_CITY.unwrap().name)

        assertTrue(CommonSqlBookProps.BOOK_NAME.isLoaded(book))
        assertFalse(CommonSqlBookProps.BOOK_DESCRIPTION.isLoaded(book))
        assertFalse(CommonSqlBookProps.STORE.isLoaded(book))
        assertTrue(TypedProp.scalar<CommonSqlBook, String>(bookType.getProp("bookName")).isLoaded(book))
    }

    @Test
    fun testGeneratedFetcherDsl() {
        val book = book()
        val bookType = (book as ImmutableSpi).__type()
        val fetcher = newFetcher(CommonSqlBook::class).by {
            bookName()
            bookEdition()
            store {
                storeName()
            }
        }
        assertEquals(platformClassOf(CommonSqlBook::class), fetcher.javaClass)
        assertSame(bookType, fetcher.immutableType)
        assertTrue(fetcher.fieldMap.containsKey("bookName"))
        assertTrue(fetcher.fieldMap.containsKey("bookEdition"))
        assertFalse(fetcher.fieldMap.containsKey("bookDescription"))
        val storeField = fetcher.fieldMap.getValue("store")
        assertFalse(storeField.isSimpleField)
        val child = storeField.childFetcher
        assertNotNull(child)
        assertTrue(child.fieldMap.containsKey("storeName"))

        val allScalars = fetcher.allScalarFields()
        assertTrue(allScalars.fieldMap.containsKey("bookName"))
        assertTrue(allScalars.fieldMap.containsKey("bookEdition"))
        assertTrue(allScalars.fieldMap.containsKey("bookDescription"))

        val allReferences = fetcher.allReferenceFields()
        assertTrue(allReferences.fieldMap.containsKey("store"))

        val removed = fetcher.remove("store")
        assertFalse(removed.fieldMap.containsKey("store"))
        assertTrue(fetcher.fieldMap.containsKey("store"))

        val added = fetcher.add("bookDescription")
        assertTrue(added.fieldMap.containsKey("bookDescription"))
        assertEquals(true, added.fieldMap.getValue("bookDescription").isSimpleField)

        assertTrue(fetcher.toString().contains("bookName"))
        assertTrue(fetcher.toString(multiLine = true).contains("store"))
    }

    @Test
    fun testCommonFetchersFactoryAndChildFetcherResolution() {
        val book = book()
        val type = (book as ImmutableSpi).__type()
        val childFetcher = Fetchers.of<CommonSqlBookStore>((store() as ImmutableSpi).__type()).add("storeName")
        val fetcher = Fetchers.of<CommonSqlBook>(type)
            .add("bookName")
            .add("store", childFetcher)
        val storeField = fetcher.fieldMap.getValue("store")
        assertSame(childFetcher, storeField.childFetcher)
        assertSame(childFetcher, storeField.getChildFetcher(false))
        assertEquals(1, childFetcher.fieldMap.size)
        assertNotNull(storeField.entityType)
        assertTrue(storeField.isSimpleField.not())
        val removed = fetcher.remove("store")
        assertFalse(removed.fieldMap.containsKey("store"))
        val recursive = Fetchers.of<CommonSqlBook>(type).addRecursion("store", null)
        assertNotNull(recursive.fieldMap.getValue("store").recursionStrategy)
    }
}
