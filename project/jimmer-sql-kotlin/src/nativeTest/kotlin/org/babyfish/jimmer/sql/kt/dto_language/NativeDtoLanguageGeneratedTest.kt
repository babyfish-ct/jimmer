package org.babyfish.jimmer.sql.kt.dto_language

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertSame
import org.babyfish.jimmer.kt.new
import org.babyfish.jimmer.sql.fetcher.DtoMetadata
import org.babyfish.jimmer.sql.kt.dto_language.dto.NativeDtoLanguageBookView
import org.babyfish.jimmer.sql.kt.dto_language.dto.NativeDtoLanguageBookMetaOnlyView
import org.babyfish.jimmer.sql.kt.dto_language.dto.NativeDtoLanguageBookInput
import org.babyfish.jimmer.sql.kt.dto_language.dto.NativeDtoLanguageBookDynamicInput
import org.babyfish.jimmer.sql.kt.dto_language.dto.NativeDtoLanguageBookSpecification

class NativeDtoLanguageGeneratedTest {
    @Test
    fun testGeneratedViewMetadataAndConversion() {
        val view = NativeDtoLanguageBookView(
            nativeBookId = 1L,
            nativeBookName = "Kotlin Native",
            nativeBookPrice = null,
            nativeBookAuthor = null
        )
        assertEquals(1L, view.toEntity().nativeBookId)
        assertEquals("Kotlin Native", view.toEntity().nativeBookName)
        val metadata: DtoMetadata<NativeDtoLanguageBook, NativeDtoLanguageBookView> =
            NativeDtoLanguageBookView.METADATA
        assertSame(metadata, DtoMetadata.of(NativeDtoLanguageBookView::class))
        assertEquals("Kotlin Native", metadata.converter.apply(view.toEntity()).nativeBookName)
    }

    @Test
    fun testGeneratedViewMetadataIsEagerlyRegistered() {
        val metadata = DtoMetadata.of<NativeDtoLanguageBook, NativeDtoLanguageBookMetaOnlyView>(
            NativeDtoLanguageBookMetaOnlyView::class
        )
        val entity = new(NativeDtoLanguageBook::class).by {
            nativeBookId = 9L
            nativeBookName = "x"
        }
        assertEquals(9L, metadata.converter.apply(entity).nativeBookId)
    }

    @Test
    fun testGeneratedInputAndSpecificationTypes() {
        val input = NativeDtoLanguageBookInput("name", null)
        assertEquals("name", input.toEntity().nativeBookName)
        val dynamic = NativeDtoLanguageBookDynamicInput(nativeBookName = "dynamic")
        assertEquals("dynamic", dynamic.toEntity().nativeBookName)
        val spec = NativeDtoLanguageBookSpecification("name")
        assertNotNull(spec)
        val empty = NativeDtoLanguageBookView(
            nativeBookId = 2L,
            nativeBookName = "Other",
            nativeBookPrice = 10,
            nativeBookAuthor = null
        )
        assertEquals(2L, empty.copy(nativeBookName = "Changed").toEntity().nativeBookId)
    }
}
