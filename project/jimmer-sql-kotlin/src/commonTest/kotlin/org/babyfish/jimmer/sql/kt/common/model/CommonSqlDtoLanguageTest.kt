package org.babyfish.jimmer.sql.kt.common.model

import org.babyfish.jimmer.kt.new
import org.babyfish.jimmer.sql.compat.PlatformClass
import org.babyfish.jimmer.sql.compat.platformClassOf
import org.babyfish.jimmer.sql.fetcher.DtoMetadata
import org.babyfish.jimmer.sql.kt.common.model.dto.CommonSqlBookDynamicInput
import org.babyfish.jimmer.sql.kt.common.model.dto.CommonSqlBookInput
import org.babyfish.jimmer.sql.kt.common.model.dto.CommonSqlBookMetaOnlyView
import org.babyfish.jimmer.sql.kt.common.model.dto.CommonSqlBookSpecification
import org.babyfish.jimmer.sql.kt.common.model.dto.CommonSqlBookView
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertSame

class CommonSqlDtoLanguageTest {

    private fun book(): CommonSqlBook = new(CommonSqlBook::class).by {
        bookId = 1L
        bookName = "Kotlin SQL"
        bookEdition = 2
        bookDescription = "desc"
        bookState = CommonSqlBookState.ACTIVE
        store = new(CommonSqlBookStore::class).by {
            storeId = 3L
            storeName = "MANNING"
        }
    }

    @Test
    fun testGeneratedViewConversionAndMetadata() {
        val view = CommonSqlBookView(
            bookId = 1L,
            bookName = "Kotlin SQL",
            bookEdition = 2,
            bookDescription = "desc",
            store = CommonSqlBookView.TargetOf_store(
                storeId = 3L,
                storeName = "MANNING"
            )
        )
        assertEquals(1L, view.bookId)
        assertEquals("Kotlin SQL", view.bookName)
        assertEquals(2, view.bookEdition)
        assertEquals("desc", view.bookDescription)
        assertEquals(3L, view.store?.storeId)
        assertEquals("MANNING", view.store?.storeName)

        val entity = view.toEntity()
        assertEquals(1L, entity.bookId)
        assertEquals("Kotlin SQL", entity.bookName)
        assertEquals(2, entity.bookEdition)
        assertEquals("desc", entity.bookDescription)
        assertEquals(3L, entity.store?.storeId)
        assertEquals("MANNING", entity.store?.storeName)

        val withStore = view.toEntity {
            bookName = "changed"
        }
        assertEquals("changed", withStore.bookName)
        assertEquals(1L, withStore.bookId)
        val copied = view.copy(bookName = "copied")
        assertEquals("Kotlin SQL", view.bookName)
        assertEquals("copied", copied.bookName)
        assertEquals("MANNING", copied.store?.storeName)

        val metadata: DtoMetadata<CommonSqlBook, CommonSqlBookView> = CommonSqlBookView.METADATA
        @Suppress("UNCHECKED_CAST")
        val viewType = platformClassOf(CommonSqlBookView::class) as PlatformClass<CommonSqlBookView>
        assertSame(metadata, DtoMetadata.of<CommonSqlBook, CommonSqlBookView>(viewType))
        val converted = metadata.converter.apply(book())
        assertEquals("Kotlin SQL", converted.bookName)
        assertEquals("MANNING", converted.store?.storeName)
    }

    @Test
    fun testGeneratedInputTypesAndSpecification() {
        val input = CommonSqlBookInput("Kotlin SQL", 2, "desc")
        val entity = input.toEntity()
        assertEquals("Kotlin SQL", entity.bookName)
        assertEquals(2, entity.bookEdition)
        assertEquals("desc", entity.bookDescription)

        val withStore = input.toEntity {
            store = new(CommonSqlBookStore::class).by {
                storeId = 4L
                storeName = "store"
            }
        }
        assertEquals("Kotlin SQL", withStore.bookName)
        assertEquals(4L, withStore.store?.storeId)
        assertEquals("store", withStore.store?.storeName)

        val copied = input.copy(bookEdition = 3)
        assertEquals(2, input.bookEdition)
        assertEquals(3, copied.bookEdition)
        assertEquals("Kotlin SQL", copied.bookName)
        val dynamic = CommonSqlBookDynamicInput(
            bookName = "dynamic",
            bookEdition = 7,
            bookDescription = "dynamic-desc"
        )
        assertEquals("dynamic", dynamic.toEntity().bookName)
        assertEquals(7, dynamic.toEntity().bookEdition)
        assertEquals("dynamic-desc", dynamic.toEntity().bookDescription)
        assertNotNull(CommonSqlBookInput.METADATA)
        assertNotNull(CommonSqlBookInput("x", 1).hashCode())
        assertEquals(CommonSqlBookInput("x", 1), CommonSqlBookInput("x", 1))
        val spec = CommonSqlBookSpecification("Kotlin SQL")
        assertNotNull(spec)
    }

    @Test
    fun testGeneratedMetaOnlyViewMetadata() {
        @Suppress("UNCHECKED_CAST")
        val viewType = platformClassOf(CommonSqlBookMetaOnlyView::class) as PlatformClass<CommonSqlBookMetaOnlyView>
        val metadata = DtoMetadata.of<CommonSqlBook, CommonSqlBookMetaOnlyView>(viewType)
        val view = metadata.converter.apply(book())
        assertEquals(1L, view.bookId)
        val direct = CommonSqlBookMetaOnlyView(1L)
        assertEquals(1L, direct.toEntity().bookId)
    }
}
