package org.babyfish.jimmer.sql.event

import org.babyfish.jimmer.kt.new
import org.babyfish.jimmer.meta.TypedProp
import org.babyfish.jimmer.runtime.ImmutableSpi
import org.babyfish.jimmer.sql.event.binlog.impl.MiddleRow
import org.babyfish.jimmer.sql.event.impl.EvictContext
import org.babyfish.jimmer.sql.kt.common.model.CommonSqlBook
import org.babyfish.jimmer.sql.kt.common.model.CommonSqlBookState
import org.babyfish.jimmer.sql.kt.common.model.CommonSqlBookStore
import org.babyfish.jimmer.sql.kt.common.model.CommonSqlBookProps
import org.babyfish.jimmer.sql.kt.common.model.by
import org.babyfish.jimmer.sql.kt.event.getChangedRef
import org.babyfish.jimmer.sql.kt.event.getUnchangedRef
import org.babyfish.jimmer.sql.kt.event.getUnchangedValue
import org.babyfish.jimmer.sql.kt.event.isChanged
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertNotEquals
import kotlin.test.assertNull
import kotlin.test.assertSame
import kotlin.test.assertTrue

private fun book(
    id: Long = 1L,
    name: String = "book",
    edition: Int = 1,
    description: String? = "desc",
    state: CommonSqlBookState = CommonSqlBookState.ACTIVE,
    store: CommonSqlBookStore? = null,
    includeDescription: Boolean = true,
    includeStore: Boolean = store != null
): CommonSqlBook = new(CommonSqlBook::class).by {
    bookId = id
    bookName = name
    bookEdition = edition
    bookState = state
    if (includeDescription) {
        bookDescription = description
    }
    if (includeStore) {
        this.store = store
    }
}

private fun store(
    id: Long = 10L,
    name: String = "store",
    city: String? = null
): CommonSqlBookStore = new(CommonSqlBookStore::class).by {
    storeId = id
    storeName = name
    storeCity = city
}

private fun bookType() = (book() as ImmutableSpi).__type()

class EventCommonTest {

    @Test
    fun testEntityEventInsert() {
        val newEntity = book(id = 1L, name = "new")
        val event = EntityEvent<CommonSqlBook>(null, newEntity, null, "insert")
        assertEquals(1L, event.id)
        assertEquals(bookType(), event.immutableType)
        assertEquals(EntityEvent.Type.INSERT, event.type)
        assertFalse(event.isEvict)
        assertNull(event.oldEntity)
        assertSame(newEntity, event.newEntity)
        assertEquals(setOf(bookType()), event.affectedTypes)
        assertEquals("insert", event.reason)
        assertNull(event.connection)
        assertTrue(event.isChanged(bookType().getProp("bookName")))
        assertEquals("new", event.getChangedRef<String>(bookType().getProp("bookName"))!!.newValue)
    }

    @Test
    fun testEntityEventDelete() {
        val oldEntity = book(id = 2L, name = "old")
        val event = EntityEvent<CommonSqlBook>(oldEntity, null, null, "delete")
        assertEquals(2L, event.id)
        assertEquals(EntityEvent.Type.DELETE, event.type)
        assertSame(oldEntity, event.oldEntity)
        assertNull(event.newEntity)
        assertTrue(event.isChanged(bookType().getProp("bookName")))
        assertEquals("old", event.getChangedRef<String>(bookType().getProp("bookName"))!!.oldValue)
    }

    @Test
    fun testEntityEventUpdateChangedAndUnchangedProps() {
        val oldEntity = book(id = 3L, name = "a", edition = 1)
        val newEntity = book(id = 3L, name = "b", edition = 1)
        val event = EntityEvent<CommonSqlBook>(oldEntity, newEntity, null, "update")
        assertEquals(EntityEvent.Type.UPDATE, event.type)
        assertEquals("a", event.getChangedRef<String>(bookType().getProp("bookName"))!!.oldValue)
        assertEquals("b", event.getChangedRef<String>(bookType().getProp("bookName"))!!.newValue)
        assertNull(event.getChangedRef<Int>(bookType().getProp("bookEdition")))
        assertEquals(1, event.getUnchangedValue<Int>(bookType().getProp("bookEdition")))
        assertNull(event.getUnchangedRef<String>(bookType().getProp("bookName")))
        assertEquals(1, event.getUnchangedValue<Int>(bookType().getProp("bookEdition")))
        assertFalse(event.isChanged(bookType().getProp("bookEdition")))
    }

    @Test
    fun testEntityEventReferenceUnchangedByTargetId() {
        val oldStore = store(10L, "old-name")
        val newStore = store(10L, "new-name")
        val oldEntity = book(id = 4L, store = oldStore, includeStore = true)
        val newEntity = book(id = 4L, store = newStore, includeStore = true)
        val event = EntityEvent<CommonSqlBook>(oldEntity, newEntity, null, null)
        assertNull(event.getChangedRef<CommonSqlBookStore>(bookType().getProp("store")))
        assertEquals(oldStore, event.getUnchangedRef<CommonSqlBookStore>(bookType().getProp("store"))?.value)
    }

    @Test
    fun testEntityEventReferenceChangedByTargetId() {
        val oldEntity = book(id = 5L, store = store(10L), includeStore = true)
        val newEntity = book(id = 5L, store = store(20L), includeStore = true)
        val event = EntityEvent<CommonSqlBook>(oldEntity, newEntity, null, null)
        val changed = event.getChangedRef<CommonSqlBookStore>(bookType().getProp("store"))!!
        assertEquals(10L, (changed.oldValue as CommonSqlBookStore).storeId)
        assertEquals(20L, (changed.newValue as CommonSqlBookStore).storeId)
    }

    @Test
    fun testEntityEventUnloadedProps() {
        val oldEntity = book(id = 6L, includeDescription = false)
        val newEntity = book(id = 6L, includeDescription = false)
        val event = EntityEvent<CommonSqlBook>(oldEntity, newEntity, null, null)
        assertNull(event.getChangedRef<String?>(bookType().getProp("bookDescription")))
        val oldOnly = book(id = 6L, includeDescription = true)
        val newWithout = book(id = 6L, includeDescription = false)
        val event2 = EntityEvent<CommonSqlBook>(oldOnly, newWithout, null, null)
        assertEquals("desc", event2.getUnchangedRef<String?>(bookType().getProp("bookDescription"))?.value)
    }

    @Test
    fun testEntityEventLogicalDeleteAndUndelete() {
        val active = book(id = 7L, state = CommonSqlBookState.ACTIVE)
        val deleted = book(id = 7L, state = CommonSqlBookState.DELETED)
        val deleteEvent = EntityEvent<CommonSqlBook>(active, deleted, null, null)
        assertEquals(EntityEvent.Type.LOGICAL_DELETED, deleteEvent.type)
        assertSame(active, deleteEvent.oldEntity)
        assertNull(deleteEvent.newEntity)

        val insertEvent = EntityEvent<CommonSqlBook>(deleted, active, null, null)
        assertEquals(EntityEvent.Type.LOGICAL_INSERTED, insertEvent.type)
        assertNull(insertEvent.oldEntity)
        assertSame(active, insertEvent.newEntity)
    }

    @Test
    fun testEntityEventValidationErrors() {
        assertFailsWith<IllegalArgumentException> { EntityEvent<CommonSqlBook>(null, null, null, null) }
        assertFailsWith<IllegalArgumentException> { EntityEvent<Any>("not immutable", null, null, null) }
        val oldBook = book(id = 8L)
        val otherBook = book(id = 9L)
        assertFailsWith<IllegalStateException> { EntityEvent<CommonSqlBook>(oldBook, otherBook, null, null) }
        val noId = new(CommonSqlBook::class).by {
            bookName = "no-id"
            bookEdition = 1
            bookState = CommonSqlBookState.ACTIVE
        }
        assertFailsWith<IllegalStateException> { EntityEvent<CommonSqlBook>(null, noId, null, null) }
        assertFailsWith<IllegalArgumentException> {
            EntityEvent<Any>(oldBook, store(), null, null)
        }
    }

    @Test
    fun testEntityEventEvict() {
        val event = EntityEvent.evict<CommonSqlBook>(bookType(), 3L, null, "evict")
        assertEquals(3L, event.id)
        assertEquals(EntityEvent.Type.EVICT, event.type)
        assertTrue(event.isEvict)
        assertFailsWith<IllegalStateException> { event.oldEntity }
        assertFailsWith<IllegalStateException> { event.newEntity }
        assertFailsWith<IllegalStateException> { event.getChangedRef<Any>(bookType().getProp("bookName")) }
        assertFailsWith<IllegalStateException> { event.isChanged(bookType().getProp("bookName")) }
        assertEquals("evict", event.reason)
        assertTrue(event.toString().contains("EntityEvent"))
    }

    @Test
    fun testEntityEventPropValidation() {
        val event = EntityEvent<CommonSqlBook>(book(id = 1L), book(id = 1L, name = "x"), null, null)
        val storeProp = (store() as ImmutableSpi).__type().getProp("storeName")
        assertFailsWith<IllegalArgumentException> { event.getChangedRef<Any>(storeProp) }
        assertFailsWith<IllegalArgumentException> { event.getUnchangedValue<Any>(storeProp) }
        assertFailsWith<IllegalArgumentException> {
            event.getChangedRef<Any>(storeProp)
        }
    }

    @Test
    fun testEntityEventEqualityHashCodeAndToString() {
        val old = book(id = 1L, name = "a")
        val new = book(id = 1L, name = "b")
        val e1 = EntityEvent<CommonSqlBook>(old, new, null, "r")
        val e2 = EntityEvent<CommonSqlBook>(old, new, null, "r")
        val e3 = EntityEvent<CommonSqlBook>(old, new, null, "other")
        assertEquals(e1, e2)
        assertEquals(e1.hashCode(), e2.hashCode())
        assertNotEquals(e1, e3)
        assertNotEquals<Any>(e1, "x")
        assertSame(e1, e1)
        assertTrue(e1.toString().contains("reason=r"))
        assertTrue(EntityEvent.evict<CommonSqlBook>(bookType(), 1L, null, null).toString().contains("id=1"))
    }

    @Test
    fun testEntityEventKotlinExtensions() {
        val old = book(id = 1L, name = "old")
        val new = book(id = 1L, name = "new")
        val event = EntityEvent<CommonSqlBook>(old, new, null, null)
        assertTrue(event.isChanged(CommonSqlBook::bookName))
        assertFalse(event.isChanged(CommonSqlBook::bookEdition))
        assertEquals("new", event.getChangedRef(CommonSqlBook::bookName)?.newValue)
        assertEquals("old", event.getChangedRef(CommonSqlBook::bookName)?.oldValue)
        assertNull(event.getChangedRef(CommonSqlBook::bookEdition))
        assertEquals(1, event.getUnchangedValue(CommonSqlBook::bookEdition))
        assertEquals(1, event.getUnchangedRef(CommonSqlBook::bookEdition)?.value)
    }

    @Test
    fun testAssociationEventEvictAttachDetachReplace() {
        val prop = bookType().getProp("store")
        val evict = AssociationEvent(prop, 1L, null, "r")
        assertEquals(AssociationEvent.Type.EVICT, evict.type)
        assertTrue(evict.isEvict)
        assertFailsWith<IllegalStateException> { evict.detachedTargetId }
        assertFailsWith<IllegalStateException> { evict.attachedTargetId }
        assertSame(prop, evict.immutableProp)
        assertEquals(1L, evict.sourceId)
        assertEquals("r", evict.reason)
        assertNull(evict.connection)
        assertTrue(evict.isChanged(prop))
        assertFalse(evict.isChanged(bookType().getProp("bookName")))

        val attach = AssociationEvent(prop, 1L, null, 10L, null, null)
        assertEquals(AssociationEvent.Type.ATTACH, attach.type)
        assertNull(attach.detachedTargetId)
        assertEquals(10L, attach.attachedTargetId)

        val detach = AssociationEvent(prop, 1L, 10L, null, null, null)
        assertEquals(AssociationEvent.Type.DETACH, detach.type)
        assertEquals(10L, detach.detachedTargetId)
        assertNull(detach.attachedTargetId)

        val replace = AssociationEvent(prop, 1L, 10L, 20L, null, null)
        assertEquals(AssociationEvent.Type.REPLACE, replace.type)
        assertEquals(10L, replace.detachedTargetId)
        assertEquals(20L, replace.attachedTargetId)
    }

    @Test
    fun testAssociationEventValidationErrors() {
        val prop = bookType().getProp("store")
        assertFailsWith<IllegalArgumentException> { AssociationEvent(null, 1L, null, null) }
        assertFailsWith<IllegalArgumentException> {
            AssociationEvent(bookType().getProp("bookName"), 1L, null, null)
        }
        assertFailsWith<IllegalArgumentException> { AssociationEvent(prop, "bad", null, null) }
        assertFailsWith<IllegalArgumentException> { AssociationEvent(prop, null, null, null) }
        assertFailsWith<IllegalArgumentException> { AssociationEvent(prop, 1L, null, null, null, null) }
        assertFailsWith<IllegalArgumentException> { AssociationEvent(prop, 1L, "bad", 2L, null, null) }
        assertFailsWith<IllegalArgumentException> { AssociationEvent(prop, 1L, 2L, "bad", null, null) }
    }

    @Test
    fun testAssociationEventEqualityHashCodeAndToString() {
        val prop = bookType().getProp("store")
        val e1 = AssociationEvent(prop, 1L, 10L, 20L, null, "r")
        val e2 = AssociationEvent(prop, 1L, 10L, 20L, null, "r")
        val e3 = AssociationEvent(prop, 1L, 10L, 20L, null, "other")
        assertEquals(e1, e2)
        assertEquals(e1.hashCode(), e2.hashCode())
        assertNotEquals(e1, e3)
        assertNotEquals<Any>(e1, "x")
        assertSame(e1, e1)
        assertTrue(e1.toString().contains("AssociationEvent"))
        assertTrue(e1.toString().contains("attachedTargetId=20"))
    }

    @Test
    fun testAssociationEventTypedPropIsChanged() {
        val prop = bookType().getProp("store")
        val event = AssociationEvent(prop, 1L, null, null)
        assertTrue(event.isChanged(CommonSqlBookProps.STORE))
        assertFalse(event.isChanged(CommonSqlBookProps.BOOK_NAME))
    }

    @Test
    fun testChangedRefToIdRef() {
        val oldStore = store(10L)
        val newStore = store(20L)
        val ref = ChangedRef<CommonSqlBookStore>(oldStore, newStore)
        val idRef = ref.toIdRef<Long>()
        assertEquals(10L, idRef.oldValue)
        assertEquals(20L, idRef.newValue)
        assertEquals("old=10,new=20", "old=${idRef.oldValue},new=${idRef.newValue}")
        assertNull(ChangedRef<CommonSqlBookStore>(null, newStore).toIdRef<Long>().oldValue)
        assertNull(ChangedRef<CommonSqlBookStore>(oldStore, null).toIdRef<Long>().newValue)
        assertFailsWith<IllegalStateException> { ChangedRef<Any>(null, null).toIdRef<Any>() }
    }

    @Test
    fun testChangedRefEqualityAndSystemMethods() {
        val a = ChangedRef("a", "b")
        val b = ChangedRef("a", "b")
        val c = ChangedRef("a", "c")
        assertEquals(a, b)
        assertEquals(a.hashCode(), b.hashCode())
        assertNotEquals(a, c)
        assertSame(a, a)
        assertNotEquals<Any>(a, "x")
        assertEquals("a", a.oldValue)
        assertEquals("b", a.newValue)
        assertTrue(a.toString().contains("ChangedRef"))
    }

    @Test
    fun testMiddleRowMerge() {
        val oldRow = MiddleRow("s1", "t1", false, "f1")
        assertNull(MiddleRow.merge(oldRow, null))
        val newRow = MiddleRow("s2", "t2", true, "f2")
        assertSame(newRow, MiddleRow.merge(null, newRow))
        val merged = MiddleRow.merge(
            MiddleRow("s1", "t1", null, "f1"),
            MiddleRow(null, null, null, null)
        )!!
        assertEquals("s1", merged.sourceId)
        assertEquals("t1", merged.targetId)
        assertEquals(null, merged.deleted)
        assertEquals("f1", merged.filteredValue)
    }

    @Test
    fun testMiddleRowMergeCompleteNewRowShortcut() {
        val oldRow = MiddleRow("s1", "t1", false, "f1")
        val newRow = MiddleRow("s2", "t2", true, "f2")
        assertSame(newRow, MiddleRow.merge(oldRow, newRow))
    }

    @Test
    fun testMiddleRowMergeKeepsOldDeletedAndFilteredFallback() {
        val merged = MiddleRow.merge(
            MiddleRow("s1", "t1", true, "f1"),
            MiddleRow(null, null, null, null)
        )!!
        assertEquals(true, merged.deleted)
        assertEquals("f1", merged.filteredValue)
        val merged2 = MiddleRow.merge(
            MiddleRow("s1", "t1", true, "f1"),
            MiddleRow("s2", null, false, null)
        )!!
        assertEquals("s2", merged2.sourceId)
        assertEquals("t1", merged2.targetId)
        assertEquals(false, merged2.deleted)
        assertEquals("f1", merged2.filteredValue)
    }

    @Test
    fun testMiddleRowToString() {
        val row = MiddleRow("s", 2, true, "fv")
        assertEquals(
            "MiddleRow{sourceId=s, targetId=2, deleted=true, filteredValue=fv}",
            row.toString()
        )
    }

    @Test
    fun testEvictContextLifecycleAndDeduplication() {
        assertNull(EvictContext.get())
        var seen: EvictContext? = null
        var nestedSeen: EvictContext? = null
        EvictContext.execute {
            seen = EvictContext.get()
            assertTrue(seen != null)
            assertTrue(seen!!.add(bookType(), 1L))
            assertFalse(seen!!.add(bookType(), 1L))
            assertTrue(seen!!.add(bookType(), 2L))
            EvictContext.execute {
                nestedSeen = EvictContext.get()
                assertSame(seen, nestedSeen)
            }
        }
        assertSame(seen, nestedSeen)
        assertNull(EvictContext.get())
    }

    @Test
    fun testEvictContextAssociationDisable() {
        val prop = bookType().getProp("store")
        val viaExecute = { action: () -> Unit ->
            EvictContext.execute(org.babyfish.jimmer.sql.compat.PlatformRunnable { action() })
        }
        viaExecute {
            val current = EvictContext.get()!!
            assertTrue(current.isAllowed(prop))
            assertTrue(current.add(prop, 1L))
            current.disable(prop)
            assertFalse(current.isAllowed(prop))
            assertFalse(current.add(prop, 2L))
            assertTrue(current.add(bookType(), 2L))
        }
    }

    @Test
    fun testEntityListenerAndAssociationListenerAreFunctional() {
        val entityEvents = mutableListOf<EntityEvent<Any>>()
        val entityListener = EntityListener<Any> { entityEvents += it }
        entityListener.onChange(EntityEvent.evict(bookType(), 1L, null, null))
        assertEquals(1, entityEvents.size)

        val associationEvents = mutableListOf<AssociationEvent>()
        val listener = AssociationListener { associationEvents += it }
        listener.onChange(AssociationEvent(bookType().getProp("store"), 1L, null, null))
        assertEquals(1, associationEvents.size)
    }
}
