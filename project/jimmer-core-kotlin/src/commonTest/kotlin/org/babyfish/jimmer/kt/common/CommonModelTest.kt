package org.babyfish.jimmer.kt.common

import org.babyfish.jimmer.Draft
import org.babyfish.jimmer.Input
import org.babyfish.jimmer.DraftObjects
import org.babyfish.jimmer.kt.hide
import org.babyfish.jimmer.kt.show
import org.babyfish.jimmer.kt.new
import org.babyfish.jimmer.kt.common.model.CommonAssociationInput
import org.babyfish.jimmer.kt.common.model.CommonAuthor
import org.babyfish.jimmer.kt.common.model.CommonBook
import org.babyfish.jimmer.kt.common.model.CommonBookDraft
import org.babyfish.jimmer.kt.common.model.CommonBookStore
import org.babyfish.jimmer.kt.common.model.CommonComplex
import org.babyfish.jimmer.kt.common.model.CommonData
import org.babyfish.jimmer.kt.common.model.CommonScalarModel
import org.babyfish.jimmer.kt.common.model.CommonTreeNode
import org.babyfish.jimmer.kt.common.model.addBy
import org.babyfish.jimmer.kt.common.model.by
import org.babyfish.jimmer.runtime.DraftSpi
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotSame
import kotlin.test.assertTrue

class CommonModelTest {

    @Test
    fun testBookDslNestedDraftsAndCopy() {
        val book = CommonBook {
            name = "SQL in Action"
            edition = 1
            createdTime = "2024-08-15 04:27:23"
            store().name = "MANNING"
            authors().addBy {
                firstName = "Jim"
                lastName = "Miller"
            }
            authors().addBy {
                firstName = "Kate"
                lastName = "Brown"
            }
        }
        assertEquals("SQL in Action", book.name)
        assertEquals(1, book.edition)
        assertEquals("MANNING", book.store?.name)
        assertEquals(2, book.authors.size)
        assertEquals("Jim Miller", book.authors[0].fullName)
        assertEquals("Kate Brown", book.authors[1].fullName)

        val copy = CommonBook(book) {
            name += "!"
            edition++
            store().name += "!"
            for (author in authors()) {
                author.firstName += "!"
            }
        }
        assertEquals("SQL in Action", book.name)
        assertEquals(1, book.edition)
        assertEquals("MANNING", book.store?.name)
        assertEquals("Jim", book.authors[0].firstName)
        assertEquals("SQL in Action!", copy.name)
        assertEquals(2, copy.edition)
        assertEquals("MANNING!", copy.store?.name)
        assertEquals("Jim!", copy.authors[0].firstName)
        assertEquals("Kate!", copy.authors[1].firstName)
    }

    @Test
    fun testDraftContextAndDraftObjects() {
        val outerAuthor = CommonAuthor { firstName = "Root" }
        assertFalse(outerAuthor is Draft)

        var innerDraft: Any? = null
        var immediateDraft: Any? = null
        val book = CommonBook {
            name = "base"
            edition = 1
            val inner = CommonAuthor { firstName = "Kate" }
            innerDraft = inner
            val immediate = CommonAuthor(true) { firstName = "Ann" }
            immediateDraft = immediate
            authors = listOf(inner, immediate)

            val storeDraft = store()
            DraftObjects.set(storeDraft, "name", "store")
            assertTrue((storeDraft as DraftSpi).__isLoaded("name"))
            DraftObjects.unload(storeDraft, "name")
            assertFalse((storeDraft as DraftSpi).__isLoaded("name"))
            DraftObjects.show(storeDraft, "name")
            assertTrue((storeDraft as DraftSpi).__isVisible("name"))
            DraftObjects.hide(storeDraft, "name")
            assertFalse((storeDraft as DraftSpi).__isVisible("name"))
            DraftObjects.show(storeDraft, "name")
            storeDraft.name = "store"
        }
        assertTrue(innerDraft is Draft)
        assertFalse(immediateDraft is Draft)
        assertEquals("base", book.name)
        assertEquals("Kate", book.authors[0].firstName)
        assertEquals("Ann", book.authors[1].firstName)
        assertEquals("store", book.store?.name)

        val hidden = CommonBook {
            name = "base"
            edition = 1
            hide(this, CommonBookDraft::name)
        }
        assertEquals("""{"edition":1}""", hidden.toString())
        val shown = CommonBook(hidden) {
            show(this, CommonBookDraft::name)
        }
        assertTrue(shown.toString().contains("\"name\":\"base\""))
        assertEquals("""{"edition":1}""", hidden.toString())

        val complex = CommonComplex {
            real = 1.0
            image = 2.0
        }
        assertNotSame(complex, CommonComplex(complex) { real = 4.0 })
    }

    @Test
    fun testDataArraysAndScalarLists() {
        val data = new(CommonData::class).by {
            list = listOf(1L, 2L)
            nestedList = listOf(listOf(3L, 4L), listOf(5L, 6L))
            arr = longArrayOf(7L, 8L)
            nestedArr = arrayOf(longArrayOf(9L, 10L), longArrayOf(11L, 2L))
        }
        assertEquals(
            """{"list":[1,2],"nestedList":[[3,4],[5,6]],"arr":[7,8],"nestedArr":[[9,10],[11,2]]}""",
            data.toString()
        )
        val copy = new(CommonData::class).by(data) {
            list = list.push(3L)
            arr = arr.copyOf() + 9L
        }
        assertEquals(listOf(1L, 2L, 3L), copy.list)
        assertEquals(listOf(1L, 2L), data.list)
        assertEquals(listOf(7L, 8L, 9L), copy.arr.toList())
    }

    @Test
    fun testRecursiveTreeNodeCopyAndImmutability() {
        val tree = CommonTreeNode {
            name = "Root"
            childNodes().addBy {
                name = "Food"
                childNodes().addBy {
                    name = "Drink"
                    childNodes().addBy { name = "Coco Cola" }
                    childNodes().addBy { name = "Fanta" }
                }
            }
        }
        val updated = CommonTreeNode(tree) {
            childNodes()[0].childNodes()[0].childNodes()[0].name += " plus"
        }
        assertEquals("Root", tree.name)
        assertEquals("Coco Cola", tree.childNodes[0].childNodes[0].childNodes[0].name)
        assertEquals("Root", updated.name)
        assertEquals("Coco Cola plus", updated.childNodes[0].childNodes[0].childNodes[0].name)
        assertEquals("Fanta", updated.childNodes[0].childNodes[0].childNodes[1].name)

        val copied = new(CommonTreeNode::class).by(tree) {
            name += " Copy"
        }
        assertNotSame(tree, copied)
        assertEquals("Root", tree.name)
        assertEquals("Root Copy", copied.name)
        assertEquals(tree.childNodes, copied.childNodes)
    }

    @Test
    fun testComplexValuesAndScalarModel() {
        val complex = new(CommonComplex::class).by {
            real = 5.0
            image = 7.0
        }
        val changed = new(CommonComplex::class).by(complex) {
            real--
            image--
        }
        assertEquals("""{"real":5.0,"image":7.0}""", complex.toString())
        assertEquals("""{"real":4.0,"image":6.0}""", changed.toString())

        val model = new(CommonScalarModel::class).by {
            id = 1L
            score = 2.5
            enabled = true
            title = "t"
            nullableInt = null
        }
        assertEquals(1L, model.id)
        assertEquals(2.5, model.score)
        assertTrue(model.enabled)
        assertEquals("t", model.title)
        assertEquals(null, model.nullableInt)
        assertEquals(
            """{"id":1,"score":2.5,"enabled":true,"title":"t","nullableInt":null}""",
            model.toString()
        )
    }

    @Test
    fun testInputMergedEntityAndMergeImmutableParts() {
        val input1 = object : Input<CommonBook> {
            override fun toEntity(): CommonBook = CommonBook {
                name = "input"
                edition = 1
            }
        }
        val input2 = object : Input<CommonBook> {
            override fun toEntity(): CommonBook = CommonBook {
                edition = 2
            }
        }
        val merged = Input.toMergedEntity(input1, input2)
        assertEquals("input", merged.name)
        assertEquals(2, merged.edition)

        val combined = org.babyfish.jimmer.compat.mergeImmutableParts(
            CommonBook { name = "left" },
            CommonBook { edition = 3 }
        ) as CommonBook
        assertEquals("left", combined.name)
        assertEquals(3, combined.edition)
    }

    @Test
    fun testAssociationInputListDraftAndCopy() {
        val input = new(CommonAssociationInput::class).by {
            parentId = 3L
            childIds() += 10L
            childIds() += 11L
        }
        assertEquals(3L, input.parentId)
        assertEquals(listOf(10L, 11L), input.childIds)

        val copy = new(CommonAssociationInput::class).by(input) {
            parentId++
            val itr = childIds().listIterator()
            while (itr.hasNext()) {
                itr.set(itr.next() + 1)
            }
        }
        assertEquals(4L, copy.parentId)
        assertEquals(listOf(11L, 12L), copy.childIds)
        assertEquals(3L, input.parentId)
        assertEquals(listOf(10L, 11L), input.childIds)
    }
}

private fun <T> List<T>.push(item: T): List<T> = this + item
