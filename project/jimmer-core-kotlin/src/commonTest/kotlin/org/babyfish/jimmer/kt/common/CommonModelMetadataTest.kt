package org.babyfish.jimmer.kt.common

import org.babyfish.jimmer.kt.common.model.CommonAuthor
import org.babyfish.jimmer.kt.common.model.CommonBook
import org.babyfish.jimmer.kt.common.model.CommonBookStore
import org.babyfish.jimmer.kt.common.model.CommonTreeNode
import org.babyfish.jimmer.kt.common.model.addBy
import org.babyfish.jimmer.meta.EmbeddedLevel
import org.babyfish.jimmer.meta.ImmutablePropCategory
import org.babyfish.jimmer.meta.KeyMatcher
import org.babyfish.jimmer.meta.NullOrderMode
import org.babyfish.jimmer.meta.OrderedItem
import org.babyfish.jimmer.meta.PropId
import org.babyfish.jimmer.meta.TargetLevel
import org.babyfish.jimmer.meta.TypedProp
import org.babyfish.jimmer.meta.getProp
import org.babyfish.jimmer.meta.isAssignableFrom
import org.babyfish.jimmer.meta.isAssociation
import org.babyfish.jimmer.meta.isReference
import org.babyfish.jimmer.runtime.ImmutableSpi
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertSame
import kotlin.test.assertTrue

class CommonModelMetadataTest {

    @Test
    fun testPropIdAndEnums() {
        val index = PropId.byIndex(2)
        assertEquals(2, index.asIndex())
        assertEquals(index, PropId.byIndex(2))
        assertEquals(index.hashCode(), PropId.byIndex(2).hashCode())
        val name = PropId.byName("name")
        assertEquals("name", name.asName())
        assertEquals(name, PropId.byName("name"))
        assertEquals(name.hashCode(), PropId.byName("name").hashCode())

        assertEquals(
            listOf("SCALAR", "SCALAR_LIST", "REFERENCE", "REFERENCE_LIST"),
            ImmutablePropCategory.entries.map { it.name }
        )
        assertFalse(ImmutablePropCategory.SCALAR.isAssociation)
        assertFalse(ImmutablePropCategory.SCALAR_LIST.isAssociation)
        assertTrue(ImmutablePropCategory.SCALAR_LIST.isList)
        assertTrue(ImmutablePropCategory.REFERENCE.isAssociation)
        assertTrue(ImmutablePropCategory.REFERENCE_LIST.isList)
        assertEquals(
            listOf("OBJECT", "ENTITY", "PERSISTENT"),
            TargetLevel.entries.map { it.name }
        )
        assertEquals(
            listOf("SCALAR", "REFERENCE", "BOTH"),
            EmbeddedLevel.entries.map { it.name }
        )
        assertTrue(EmbeddedLevel.SCALAR.hasScalar())
        assertFalse(EmbeddedLevel.SCALAR.hasReference())
        assertTrue(EmbeddedLevel.REFERENCE.hasReference())
        assertTrue(EmbeddedLevel.BOTH.hasScalar())
        assertTrue(EmbeddedLevel.BOTH.hasReference())
    }

    @Test
    fun testGeneratedImmutableTypeAndProps() {
        val bookType = (CommonBook { name = "x" } as ImmutableSpi).__type()
        val authorType = (CommonAuthor { firstName = "x" } as ImmutableSpi).__type()
        val storeType = (CommonBookStore { name = "x" } as ImmutableSpi).__type()
        val treeType = (org.babyfish.jimmer.kt.common.model.CommonTreeNode { name = "x" } as ImmutableSpi).__type()

        assertEquals(
            listOf("name", "edition", "createdTime", "store", "authors"),
            bookType.props.keys.toList()
        )
        assertEquals(bookType.props.keys, bookType.declaredProps.keys)
        assertTrue(bookType.isAssignableFrom(bookType))
        assertFalse(bookType.isAssignableFrom(authorType))
        assertFalse(bookType.isAssignableFrom(treeType))

        val nameProp = bookType.getProp("name")
        val editionProp = bookType.getProp("edition")
        val storeProp = bookType.getProp("store")
        val authorsProp = bookType.getProp("authors")
        assertEquals("name", nameProp.name)
        assertEquals(PropId.byIndex(0), nameProp.id)
        assertEquals("edition", editionProp.name)
        assertEquals(PropId.byIndex(1), editionProp.id)
        assertSame(bookType, nameProp.declaringType)
        assertEquals(ImmutablePropCategory.SCALAR, nameProp.category)
        assertEquals(ImmutablePropCategory.REFERENCE, storeProp.category)
        assertEquals(ImmutablePropCategory.REFERENCE_LIST, authorsProp.category)
        assertSame(storeType, storeProp.targetType)
        assertSame(authorType, authorsProp.targetType)
        assertSame(nameProp, bookType.getProp(PropId.byIndex(0)))
        assertSame(storeProp, bookType.getProp("store"))

        assertFalse(nameProp.isAssociation(TargetLevel.OBJECT))
        assertFalse(nameProp.isAssociation(TargetLevel.PERSISTENT))
        assertFalse(nameProp.mappedBy != null)
        assertFalse(nameProp.isMiddleTableDefinition)
    }

    @Test
    fun testGeneratedImmutableSpiAndTypedProps() {
        val book = CommonBook {
            name = "book"
            edition = 2
            store().name = "store"
            authors().addBy { firstName = "Jim" }
        }
        val spi = book as ImmutableSpi
        val bookType = spi.__type()
        assertSame((CommonBook { name = "other" } as ImmutableSpi).__type(), bookType)
        assertTrue(spi.__isLoaded("name"))
        assertTrue(spi.__isLoaded(PropId.byIndex(0)))
        assertFalse(spi.__isLoaded("createdTime"))
        assertEquals("book", spi.__get("name"))
        assertEquals(2, spi.__get("edition"))
        assertEquals(2, spi.__get(PropId.byIndex(1)))
        assertTrue(spi.__isVisible("name"))
        assertTrue(spi.__equals(book, true))
        assertFalse(spi.__equals(null, false))
        assertEquals(spi.__hashCode(false), book.hashCode())

        val nameProp = bookType.getProp("name")
        val typedName = TypedProp.scalar<CommonBook, String>(nameProp)
        assertSame(nameProp, typedName.unwrap())
        assertTrue(typedName.isLoaded(book))
        assertTrue(typedName.isLoaded(
            CommonBook {
                name = "loaded"
            }
        ))
        assertFalse(typedName.isLoaded(CommonBook { edition = 2 }))
        val desc = typedName.desc()
        assertTrue(desc.isDesc)
        assertFalse(desc.isNullsFirst)
        assertFalse(desc.isNullsLast)
        assertTrue(desc.nullsFirst().isNullsFirst)
        assertTrue(desc.nullsLast().isNullsLast)
        assertTrue(typedName.asc().isDesc.not())
        assertSame(nameProp, desc.unwrap())
    }

    @Test
    fun testKeyMatcherAndOrderedItem() {
        val bookType = (CommonBook { name = "x" } as ImmutableSpi).__type()
        val nameProp = bookType.getProp("name")
        val editionProp = bookType.getProp("edition")
        assertTrue(KeyMatcher.EMPTY.toMap().isEmpty())
        assertTrue(KeyMatcher.EMPTY.allProps.isEmpty())
        assertEquals(null, KeyMatcher.EMPTY.match("anything"))
        assertEquals(null, KeyMatcher.EMPTY.match(listOf(nameProp)))
        assertTrue(KeyMatcher.EMPTY.missedProps(listOf(nameProp)).isEmpty())
        assertEquals(null, KeyMatcher.EMPTY.getGroup("key"))

        val group = KeyMatcher.Group("key", setOf(nameProp, editionProp))
        assertEquals("key", group.name)
        assertEquals(setOf(nameProp, editionProp), group.props)
        assertEquals(group, KeyMatcher.Group("key", setOf(editionProp, nameProp)))
        assertEquals(group.hashCode(), KeyMatcher.Group("key", setOf(editionProp, nameProp)).hashCode())
        assertTrue(group.toString().contains("key"))

        val item = OrderedItem(nameProp, true, NullOrderMode.NULLS_FIRST)
        assertSame(nameProp, item.prop)
        assertTrue(item.isDesc)
        assertEquals(NullOrderMode.NULLS_FIRST, item.nullsOrder)
        assertEquals(item, OrderedItem(nameProp, true, NullOrderMode.NULLS_LAST))
        assertEquals(item.hashCode(), OrderedItem(nameProp, true, NullOrderMode.NULLS_LAST).hashCode())
        assertFalse(item.equals(OrderedItem(nameProp, false, NullOrderMode.NULLS_FIRST)))
        assertTrue(item.toString().contains("desc=true"))
        assertTrue(item.toString().contains("name"))
    }
}
