package org.babyfish.jimmer.kt.common

import org.babyfish.jimmer.Draft
import org.babyfish.jimmer.kt.common.model.CommonAuthor
import org.babyfish.jimmer.kt.common.model.CommonBook
import org.babyfish.jimmer.kt.common.model.CommonBookDraft
import org.babyfish.jimmer.kt.common.model.addBy
import org.babyfish.jimmer.kt.common.model.by
import org.babyfish.jimmer.kt.hide
import org.babyfish.jimmer.kt.new
import org.babyfish.jimmer.kt.show
import org.babyfish.jimmer.runtime.DraftSpi
import org.babyfish.jimmer.runtime.ImmutableSpi
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertSame
import kotlin.test.assertTrue

class CommonModelEdgeCasesTest {

    @Test
    fun testVisibilityOnlyChangesDoNotMutateBase() {
        val base = CommonBook {
            name = "base"
            edition = 1
            hide(this, CommonBookDraft::name)
        }
        val shown = new(CommonBook::class).by(base) {
            show(this, CommonBookDraft::name)
        }
        assertEquals("""{"edition":1}""", base.toString())
        assertEquals("""{"name":"base","edition":1}""", shown.toString())
        assertSame(shown, new(CommonBook::class).by(shown) { show(this, CommonBookDraft::name) })
    }

    @Test
    fun testVisibilityByStringAndPropId() {
        val prop = (CommonBook { name = "base"; edition = 1 } as ImmutableSpi)
            .__type()
            .getProp("name")
        for (key in listOf<Any>(prop.name, prop.id)) {
            val base = CommonBook {
                name = "base"
                edition = 1
                hide(this, CommonBookDraft::name)
            }
            val shown = new(CommonBook::class).by(base) {
                val draft = this as DraftSpi
                when (key) {
                    is String -> draft.__show(key, true)
                    else -> draft.__show(key as org.babyfish.jimmer.meta.PropId, true)
                }
            }
            assertEquals("""{"edition":1}""", base.toString())
            assertEquals("""{"name":"base","edition":1}""", shown.toString())
        }
    }

    @Test
    fun testBaseObjectUnchangedAfterCreatingDerivedObject() {
        val original = CommonBook {
            name = "original"
            edition = 1
            hide(this, CommonBookDraft::name)
        }
        val originalState = original.toString()
        val modified = new(CommonBook::class).by(original) {
            name = "modified"
            edition = 2
            show(this, CommonBookDraft::name)
        }
        assertEquals("""{"edition":1}""", originalState)
        assertEquals("""{"name":"modified","edition":2}""", modified.toString())
        assertEquals("original", original.name)
        assertEquals("modified", modified.name)
    }

    @Test
    fun testMultipleDerivedObjectsDoNotInterfere() {
        val base = CommonBook {
            name = "base"
            edition = 1
            hide(this, CommonBookDraft::name)
        }
        val baseState = base.toString()
        val derived1 = new(CommonBook::class).by(base) {
            name = "derived1"
            show(this, CommonBookDraft::name)
        }
        val derived2 = new(CommonBook::class).by(base) {
            name = "derived2"
        }
        assertEquals("""{"edition":1}""", baseState)
        assertEquals("""{"name":"derived1","edition":1}""", derived1.toString())
        assertEquals("derived1", derived1.name)
        assertEquals("""{"edition":1}""", derived2.toString())
        assertEquals("derived2", derived2.name)
        assertEquals("base", base.name)
        assertEquals(1, base.edition)
        assertEquals("""{"edition":1}""", base.toString())
    }

    @Test
    fun testDraftToStringInsideBuilder() {
        val builder = StringBuilder()
        CommonBook {
            name = "SQL in Action"
            edition = 1
            store().name = "MANNING"
            authors().addBy {
                firstName = "James"
                lastName = "Miller"
            }
            authors().addBy {
                firstName = "Cramer"
                lastName = "London"
            }
            builder.append(this)
        }
        assertEquals(
            """{"name":"SQL in Action","edition":1,"store":{"name":"MANNING"},"authors":[{"firstName":"James","lastName":"Miller"},{"firstName":"Cramer","lastName":"London"}]}""",
            builder.toString()
        )
    }

    @Test
    fun testRequiredAndRequiresNewDraftContext() {
        var requiredDraft: Any? = null
        var immediate: Any? = null
        val book = CommonBook {
            name = "SQL in Action"
            edition = 1
            val author1 = CommonAuthor { firstName = "Jim" }
            val author2 = CommonAuthor { firstName = "Jim" }
            requiredDraft = author1
            immediate = CommonAuthor(true) { firstName = "Jim" }
            authors = listOf(author1, author2)
        }
        assertTrue(requiredDraft is Draft)
        assertFalse(immediate is Draft)
        assertEquals(
            """{"name":"SQL in Action","edition":1,"authors":[{"firstName":"Jim"},{"firstName":"Jim"}]}""",
            book.toString()
        )
    }
}
