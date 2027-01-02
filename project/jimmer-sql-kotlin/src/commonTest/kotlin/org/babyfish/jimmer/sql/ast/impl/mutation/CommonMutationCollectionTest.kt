package org.babyfish.jimmer.sql.ast.impl.mutation

import org.babyfish.jimmer.kt.new
import org.babyfish.jimmer.meta.ImmutableProp
import org.babyfish.jimmer.meta.ImmutableType
import org.babyfish.jimmer.meta.TypedProp
import org.babyfish.jimmer.runtime.ImmutableSpi
import org.babyfish.jimmer.sql.ast.TypeMatchMode
import org.babyfish.jimmer.sql.ast.mutation.AffectedTable
import org.babyfish.jimmer.sql.ast.mutation.BatchSaveResult
import org.babyfish.jimmer.sql.ast.mutation.DeleteResult
import org.babyfish.jimmer.sql.ast.mutation.SimpleSaveResult
import org.babyfish.jimmer.sql.ast.mutation.UpsertMask
import org.babyfish.jimmer.sql.ast.tuple.Tuple2
import org.babyfish.jimmer.sql.cache.CacheDisableConfig
import org.babyfish.jimmer.sql.compat.PlatformClass
import org.babyfish.jimmer.sql.compat.PlatformFunction
import org.babyfish.jimmer.sql.compat.PlatformPredicate
import org.babyfish.jimmer.sql.compat.platformClassOf
import org.babyfish.jimmer.sql.kt.KCacheDisableDsl
import org.babyfish.jimmer.sql.kt.ast.mutation.addInsertableProp
import org.babyfish.jimmer.sql.kt.ast.mutation.addUpdatableProp
import org.babyfish.jimmer.sql.kt.common.model.CommonSqlBook
import org.babyfish.jimmer.sql.kt.common.model.CommonSqlBookProps
import org.babyfish.jimmer.sql.kt.common.model.CommonSqlBookState
import org.babyfish.jimmer.sql.kt.common.model.CommonSqlBookStore
import org.babyfish.jimmer.sql.kt.common.model.dto.CommonSqlBookView
import org.babyfish.jimmer.sql.kt.common.model.by
import org.babyfish.jimmer.sql.kt.common.model.bookId
import org.babyfish.jimmer.sql.kt.common.model.bookName
import org.babyfish.jimmer.sql.kt.common.model.storeName
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertNotEquals
import kotlin.test.assertNull
import kotlin.test.assertSame
import kotlin.test.assertTrue

private fun mkStore(id: Long = 10L, name: String = "store"): CommonSqlBookStore =
    new(CommonSqlBookStore::class).by {
        storeId = id
        storeName = name
    }

private fun mkBook(
    id: Long = 1L,
    name: String = "book",
    edition: Int = 1,
    state: CommonSqlBookState = CommonSqlBookState.ACTIVE,
    store: CommonSqlBookStore? = null,
    includeId: Boolean = true,
    includeState: Boolean = true,
    includeStore: Boolean = store != null
): CommonSqlBook = new(CommonSqlBook::class).by {
    if (includeId) bookId = id
    bookName = name
    bookEdition = edition
    bookDescription = "desc"
    if (includeState) bookState = state
    this.store = store
}

private fun bookType(): ImmutableType = (mkBook() as ImmutableSpi).__type()

private fun bookProp(name: String): ImmutableProp = bookType().getProp(name)

private fun storeType(): ImmutableType = (mkStore() as ImmutableSpi).__type()

class CommonMutationCollectionTest {

    @Test
    fun testDisconnectingTypeEntriesAndPredicate() {
        assertEquals(
            listOf("CHECKING", "NONE", "SET_NULL", "LOGICAL_DELETE", "PHYSICAL_DELETE"),
            DisconnectingType.entries.map { it.name }
        )
        assertFalse(DisconnectingType.CHECKING.isDelete())
        assertFalse(DisconnectingType.NONE.isDelete())
        assertFalse(DisconnectingType.SET_NULL.isDelete())
        assertTrue(DisconnectingType.LOGICAL_DELETE.isDelete())
        assertTrue(DisconnectingType.PHYSICAL_DELETE.isDelete())
    }

    @Test
    fun testTypeMatchModesResolution() {
        val book = bookType()
        assertEquals(TypeMatchMode.EXACT, TypeMatchModes.resolve(book, null))
        assertEquals(TypeMatchMode.EXACT, TypeMatchModes.resolve(book, TypeMatchMode.AUTO))
        assertEquals(TypeMatchMode.POLYMORPHIC, TypeMatchModes.resolve(book, TypeMatchMode.POLYMORPHIC))
        assertEquals(TypeMatchMode.EXACT, TypeMatchModes.resolve(book, TypeMatchMode.EXACT))
        assertTrue(TypeMatchModes.isPolymorphic(book, TypeMatchMode.POLYMORPHIC))
        assertFalse(TypeMatchModes.isPolymorphic(book, null))
        TypeMatchModes.validateExact(book, TypeMatchMode.EXACT, "update")
        TypeMatchModes.validateExact(book, null, "delete")
    }

    @Test
    fun testTypeMatchModeEnums() {
        assertEquals(
            listOf("AUTO", "EXACT", "POLYMORPHIC"),
            TypeMatchMode.entries.map { it.name }
        )
        assertEquals(
            listOf("INSERT", "UPDATE", "UPSERT"),
            SaveReturningKind.entries.map { it.name }
        )
        assertEquals(
            listOf("ID", "KEY", "ORDER"),
            SaveReturningMatchMode.entries.map { it.name }
        )
        assertEquals(
            listOf("VALUE", "DEFAULT", "NULL", "SEQUENCE"),
            SaveReturningValueMode.entries.map { it.name }
        )
    }

    @Test
    fun testTupleIdPairsEmpty() {
        val idPairs = TupleIdPairsImpl(emptyList())
        assertTrue(idPairs.isEmpty())
        assertTrue(idPairs.tuples().isEmpty())
        assertTrue(idPairs.entries().isEmpty())
        assertEquals("TupleIdPairs[]", idPairs.toString())
    }

    @Test
    fun testTupleIdPairsTuplesAndEntriesGrouping() {
        val tuples = listOf(
            Tuple2<Any?, Any?>(1L, 10L),
            Tuple2<Any?, Any?>(1L, 11L),
            Tuple2<Any?, Any?>(2L, 20L),
            Tuple2<Any?, Any?>(1L, 10L)
        )
        val idPairs = TupleIdPairsImpl(tuples)
        assertFalse(idPairs.isEmpty())
        assertEquals(tuples, idPairs.tuples().toList())
        val entries = idPairs.entries().toList()
        assertEquals(2, entries.size)
        assertEquals(1L, entries[0]._1)
        assertEquals(listOf<Any?>(10L, 11L, 10L), entries[0]._2.toList())
        assertEquals(2L, entries[1]._1)
        assertEquals(listOf<Any?>(20L), entries[1]._2.toList())
        assertSame(idPairs.entries(), idPairs.entries())
    }

    @Test
    fun testTupleIdPairsNullKeysAndValues() {
        val idPairs = TupleIdPairsImpl(
            listOf(
                Tuple2<Any?, Any?>(null, 1L),
                Tuple2<Any?, Any?>(null, 2L),
                Tuple2<Any?, Any?>(3L, null)
            )
        )
        val entries = idPairs.entries().toList()
        assertEquals(2, entries.size)
        assertEquals(listOf<Any?>(1L, 2L), entries[0]._2.toList())
        assertEquals(listOf<Any?>(null), entries[1]._2.toList())
    }

    @Test
    fun testIdPairsOfFactoriesAndRetain() {
        val fromVararg = IdPairs.of(Tuple2<Any?, Any?>(1L, 2L), Tuple2<Any?, Any?>(3L, 4L))
        assertEquals(2, fromVararg.tuples().size)
        val retain = IdPairs.retain(fromVararg)
        assertEquals(2, retain.tuples().size)
        assertTrue(retain.isEmpty().not())
        val retain2 = IdPairs.retain(retain)
        assertSame(retain, retain2)
    }

    @Test
    fun testNoTargetEntityIdPairsFromEntities() {
        val pairs = NoTargetEntityIdPairsImpl(listOf<ImmutableSpi>(mkBook(1L) as ImmutableSpi, mkBook(2L) as ImmutableSpi))
        assertTrue(pairs.tuples().isEmpty())
        assertFalse(pairs.isEmpty())
        val entries = pairs.entries().toList()
        assertEquals(2, entries.size)
        assertEquals(1L, entries[0]._1)
        assertTrue(entries[0]._2.isEmpty())
        assertEquals(2L, entries[1]._1)
        assertTrue(entries[1]._2.isEmpty())
        assertTrue(pairs.toString().contains("NoTargetEntityIdPairsImpl"))
    }

    @Test
    fun testNoTargetEntityIdPairsFromEmptyEntitiesAndFromIdPairs() {
        val empty = NoTargetEntityIdPairsImpl(emptyList<ImmutableSpi>())
        assertTrue(empty.entries().isEmpty())
        // The implementation reports isEmpty=false even when there are no entries.
        assertFalse(empty.isEmpty())
        val source = TupleIdPairsImpl(listOf(Tuple2<Any?, Any?>(1L, 10L), Tuple2<Any?, Any?>(1L, 11L)))
        val pairs = NoTargetEntityIdPairsImpl(source)
        assertEquals(1, pairs.entries().size)
        assertEquals(1L, pairs.entries().first()._1)
        assertTrue(pairs.entries().first()._2.isEmpty())
    }

    @Test
    fun testEntityCollectionFactory() {
        val list = EntityCollection.of<Any>(emptyArray())
        assertTrue(list is EntityList<*>)
        val set = EntityCollection.of<Any>(arrayOf(bookProp("bookId").id))
        assertTrue(set is EntitySet<*>)
        assertTrue(list.isEmpty())
        assertTrue(set.isEmpty())
    }

    @Test
    fun testEntityListOperations() {
        val list = EntityList<Int>()
        assertTrue(list.isEmpty())
        assertTrue(list.add(1))
        assertTrue(list.addAll(listOf(2, 3)))
        assertEquals(3, list.size)
        assertTrue(list.contains(2))
        assertTrue(list.containsAll(listOf(1, 3)))
        assertFalse(list.containsAll(listOf(1, 4)))
        assertEquals(listOf(1, 2, 3), list.toList())
        assertEquals(emptyList(), EntityList<Int>().toList())
        assertEquals(0, EntityList<Int>(10).size)
    }

    @Test
    fun testEntityListItems() {
        val list = EntityList<String>()
        list.add("a")
        list.add("b")
        val items = list.items().toList()
        assertEquals(2, items.size)
        assertEquals("a", items[0].getEntity())
        assertEquals(listOf("a"), items[0].getOriginalEntities().toList())
        assertEquals("b", items[1].getEntity())
        assertEquals(listOf("b"), items[1].getOriginalEntities().toList())
        assertTrue(list.items().toString().contains("entity:a"))
    }

    @Test
    fun testEntityListRejectsMutations() {
        val list = EntityList<Int>()
        list.add(1)
        assertFailsWith<UnsupportedOperationException> { list.remove(1) }
        assertFailsWith<UnsupportedOperationException> { list.removeAll(listOf(1)) }
        assertFailsWith<UnsupportedOperationException> { list.retainAll(listOf(1)) }
        assertFailsWith<UnsupportedOperationException> { list.clear() }
    }

    @Test
    fun testEntitySetAddDedupAndMergeOriginalEntities() {
        val set = EntitySet<CommonSqlBook>(arrayOf(bookProp("bookId").id))
        assertTrue(set.isEmpty())
        val first = mkBook(1L, "a")
        val second = mkBook(1L, "b")
        assertTrue(set.add(first))
        assertFalse(set.add(second))
        assertEquals(1, set.size)
        assertTrue(set.contains(first))
        val item = set.items().single()
        assertSame(second, item.getEntity())
        assertEquals(listOf(first, second), item.getOriginalEntities().toList())
        assertSame(second, set.first())
    }

    @Test
    fun testEntitySetAddAllAndContainsAll() {
        val set = EntitySet<CommonSqlBook>(arrayOf(bookProp("bookId").id))
        val books = listOf(mkBook(1L), mkBook(2L), mkBook(3L))
        assertTrue(set.addAll(books))
        assertFalse(set.addAll(books))
        assertEquals(3, set.size)
        assertTrue(set.containsAll(books))
        assertTrue(set.containsAll(listOf(mkBook(1L))))
    }

    @Test
    fun testEntitySetMultipleKeyProps() {
        val set = EntitySet<CommonSqlBook>(
            arrayOf(bookProp("bookName").id, bookProp("bookEdition").id)
        )
        assertTrue(set.add(mkBook(1L, "a", 1)))
        assertTrue(set.add(mkBook(2L, "a", 2)))
        assertFalse(set.add(mkBook(3L, "a", 1)))
        assertTrue(set.add(mkBook(4L, "b", 1)))
        assertEquals(3, set.size)
    }

    @Test
    fun testEntitySetIteratorAndRemove() {
        val set = EntitySet<CommonSqlBook>(arrayOf(bookProp("bookId").id))
        val b1 = mkBook(1L)
        val b2 = mkBook(2L)
        set.add(b1)
        set.add(b2)
        val iterator = set.iterator()
        assertTrue(iterator.hasNext())
        val removed = iterator.next()
        assertEquals(1L, removed.bookId)
        iterator.remove()
        assertEquals(1, set.size)
        assertFalse(set.contains(b1))
        assertTrue(set.contains(b2))
        assertEquals(listOf(2L), set.map { it.bookId })
    }

    @Test
    fun testEntitySetIteratorFailures() {
        val set = EntitySet<CommonSqlBook>(arrayOf(bookProp("bookId").id))
        val iterator = set.iterator()
        assertFalse(iterator.hasNext())
        assertFailsWith<NoSuchElementException> { iterator.next() }
        assertFailsWith<IllegalStateException> { iterator.remove() }

        set.add(mkBook(1L))
        val itr2 = set.iterator()
        itr2.next()
        set.add(mkBook(2L))
        assertFailsWith<ConcurrentModificationException> { itr2.hasNext() }
        assertFailsWith<ConcurrentModificationException> { itr2.next() }
        assertFailsWith<ConcurrentModificationException> { itr2.remove() }
    }

    @Test
    fun testEntitySetRejectsUnsupportedAndFirstEmpty() {
        val set = EntitySet<CommonSqlBook>(arrayOf(bookProp("bookId").id))
        assertFailsWith<NoSuchElementException> { set.first() }
        assertFailsWith<UnsupportedOperationException> { set.remove(mkBook(1L)) }
        assertFailsWith<UnsupportedOperationException> { set.removeAll(listOf(mkBook(1L))) }
        assertFailsWith<UnsupportedOperationException> { set.retainAll(listOf(mkBook(1L))) }
        assertFailsWith<UnsupportedOperationException> { set.clear() }
    }

    @Test
    fun testEntitySetToStringAndGrow() {
        val set = EntitySet<CommonSqlBook>(arrayOf(bookProp("bookId").id))
        for (i in 1L..20L) {
            assertTrue(set.add(mkBook(i, "book-$i")))
        }
        assertEquals(20, set.size)
        assertEquals(20, set.toList().size)
        assertTrue(set.toString().contains("book-1"))
        assertTrue(set.items().toString().contains("entity"))
        assertEquals(1, set.first().bookId)
    }

    @Test
    fun testEntityIdPairsReferenceAssociation() {
        val rows = listOf<ImmutableSpi>(
            mkBook(1L, store = mkStore(10L)) as ImmutableSpi,
            mkBook(2L, store = null) as ImmutableSpi,
            mkBook(3L, store = mkStore(20L)) as ImmutableSpi
        )
        val pairs = EntityIdPairsImpl(rows, bookProp("store"))
        assertEquals(
            listOf(Tuple2<Any?, Any?>(1L, 10L), Tuple2<Any?, Any?>(3L, 20L)),
            pairs.tuples().toList()
        )
        val entries = pairs.entries().toList()
        assertEquals(3, entries.size)
        assertEquals(listOf<Any?>(10L), entries[0]._2.toList())
        assertTrue(entries[1]._2.isEmpty())
        assertEquals(listOf<Any?>(20L), entries[2]._2.toList())
        assertFalse(pairs.isEmpty())
        assertTrue(pairs.toString().contains("EntityIdPairs"))
    }

    @Test
    fun testEntityIdPairsTargetFilter() {
        val rows = listOf<ImmutableSpi>(
            mkBook(1L, store = mkStore(10L)) as ImmutableSpi,
            mkBook(2L, store = mkStore(20L)) as ImmutableSpi
        )
        val pairs = EntityIdPairsImpl(
            rows,
            bookProp("store"),
            PlatformPredicate { spi ->
                (spi as ImmutableSpi).__get((spi.__type().idProp).id) == 10L
            }
        )
        assertEquals(listOf(Tuple2<Any?, Any?>(1L, 10L)), pairs.tuples().toList())
        val entries = pairs.entries().toList()
        assertEquals(1, entries.size)
        assertEquals(1L, entries[0]._1)
    }

    @Test
    fun testEntityIdPairsEmptyAndInvalidProp() {
        val empty = EntityIdPairsImpl(emptyList<ImmutableSpi>(), bookProp("store"))
        assertTrue(empty.isEmpty())
        assertTrue(empty.tuples().isEmpty())
        assertTrue(empty.entries().isEmpty())
        assertFailsWith<IllegalArgumentException> {
            EntityIdPairsImpl(listOf<ImmutableSpi>(mkBook() as ImmutableSpi), bookProp("bookName"))
        }
    }

    @Test
    fun testEmbeddableObjectsCompletion() {
        assertTrue(EmbeddableObjects.isCompleted(mkBook() as ImmutableSpi))
        val partial = mkBook(includeId = false)
        assertFalse(EmbeddableObjects.isCompleted(partial as ImmutableSpi))
        assertTrue(EmbeddableObjects.isCompleted(mkStore() as ImmutableSpi))
        assertFailsWith<IllegalArgumentException> { EmbeddableObjects.isCompleted("not immutable") }
    }

    @Test
    fun testKeysValueOfLoadedAndUnloadedLogicalDeleted() {
        val loaded = mkBook(state = CommonSqlBookState.DELETED) as ImmutableSpi
        assertEquals(CommonSqlBookState.DELETED, Keys.valueOf(loaded, bookProp("bookState")))
        val unloaded = mkBook(includeState = false) as ImmutableSpi
        assertEquals(CommonSqlBookState.ACTIVE, Keys.valueOf(unloaded, bookProp("bookState")))
        assertEquals("book", Keys.valueOf(mkBook() as ImmutableSpi, bookProp("bookName")))
    }

    @Test
    fun testKeysSingleCompositeAndReferenceKeys() {
        val book = mkBook(1L, "book", 2, store = mkStore(10L)) as ImmutableSpi
        assertEquals("book", Keys.keyOf(book, listOf(bookProp("bookName"))))
        assertEquals(
            Tuple2("book", 2),
            Keys.keyOf(book, listOf(bookProp("bookName"), bookProp("bookEdition")))
        )
        assertEquals(10L, Keys.keyOf(book, listOf(bookProp("store"))))
    }

    @Test
    fun testMutationKeysLogicalDeletedHandling() {
        val bookType = bookType()
        val matching = MutationKeys.matchingKeyProps(bookType, listOf(bookProp("bookName")))
        assertTrue(matching.contains(bookProp("bookName")))
        val alreadyIncluded = MutationKeys.matchingKeyProps(
            bookType,
            listOf(bookProp("bookName"), bookProp("bookState"))
        )
        assertEquals(2, alreadyIncluded.count { it == bookProp("bookName") || it == bookProp("bookState") })
        val keys = MutationKeys.keyAndLogicalDeletedProps(bookType, listOf(bookProp("bookName")))
        assertEquals(listOf(bookProp("bookName"), bookProp("bookState")), keys)
        assertNull(MutationKeys.logicalDeletedConflictPredicate(bookType))
        assertEquals(
            "book",
            Keys.keyOf(
                mkBook(1L, "book", state = CommonSqlBookState.ACTIVE) as ImmutableSpi,
                listOf(bookProp("bookName"))
            )
        )
    }

    @Test
    fun testSimpleSaveResultPropertiesAndToString() {
        val original = mkBook(1L)
        val modified = mkBook(1L, "changed")
        val map = mapOf(AffectedTable.of(platformClassOf(CommonSqlBook::class)) to 1)
        val result = SimpleSaveResult(map, original, modified)
        assertEquals(1, result.totalAffectedRowCount)
        assertSame(map, result.affectedRowCountMap)
        assertSame(original, result.originalEntity)
        assertSame(modified, result.modifiedEntity)
        assertTrue(result.isAccepted)
        assertTrue(result.isModified)
        assertTrue(result.toString().contains("totalAffectedRowCount=1"))
    }

    @Test
    fun testSimpleSaveResultRejectedAndUnmodified() {
        val original = mkBook(1L)
        val result = SimpleSaveResult(
            mapOf(AffectedTable.of(platformClassOf(CommonSqlBook::class)) to 0),
            original,
            original,
            false
        )
        assertFalse(result.isAccepted)
        assertFalse(result.isModified)
        assertEquals(0, result.getAffectedRowCount(AffectedTable.of(platformClassOf(CommonSqlBook::class))))
        assertEquals(0, result.getAffectedRowCount(AffectedTable.of(platformClassOf(CommonSqlBookStore::class))))
    }

    @Test
    fun testSimpleSaveResultEqualityHashCode() {
        val original = mkBook(1L)
        val modified = mkBook(1L, "changed")
        val map = mapOf(AffectedTable.of(platformClassOf(CommonSqlBook::class)) to 1)
        val a = SimpleSaveResult(map, original, modified)
        val b = SimpleSaveResult(map, original, modified)
        assertEquals(a, b)
        assertEquals(a.hashCode(), b.hashCode())
        assertSame(a, a)
        assertNotEquals(a, SimpleSaveResult(map, original, mkBook(1L, "other")))
        assertNotEquals<Any>(a, "x")
    }

    @Test
    fun testSimpleSaveResultToView() {
        val original = mkBook(1L)
        val modified = mkBook(1L, "changed")
        val result = SimpleSaveResult(
            mapOf(AffectedTable.of(platformClassOf(CommonSqlBook::class)) to 2),
            original,
            modified
        )
        val view = result.toView(PlatformFunction { entity ->
            CommonSqlBookView(
                bookId = entity.bookId,
                bookName = entity.bookName,
                bookEdition = entity.bookEdition,
                bookDescription = entity.bookDescription
            )
        })
        assertEquals("changed", view.modifiedView.bookName)
        assertSame(original, view.originalEntity)
        assertSame(modified, view.modifiedEntity)
        assertEquals(2, view.totalAffectedRowCount)
        assertTrue(view.isAccepted)
        assertTrue(view.toString().contains("SimpleSaveResult.View"))
    }

    @Test
    fun testBatchSaveResultItemsAndToString() {
        val o1 = mkBook(1L)
        val m1 = mkBook(1L, "m1")
        val o2 = mkBook(2L)
        val item1 = BatchSaveResult.Item(o1, m1)
        val item2 = BatchSaveResult.Item(o2, o2, false)
        assertSame(o1, item1.originalEntity)
        assertSame(m1, item1.modifiedEntity)
        assertTrue(item1.isAccepted)
        assertTrue(item1.isModified)
        assertFalse(item2.isAccepted)
        assertFalse(item2.isModified)
        val result = BatchSaveResult(
            mapOf(AffectedTable.of(platformClassOf(CommonSqlBook::class)) to 2),
            listOf(item1, item2)
        )
        assertEquals(2, result.items.size)
        assertEquals(2, result.totalAffectedRowCount)
        assertTrue(result.toString().contains("BatchSaveResult"))
        assertTrue(item1.toString().startsWith("Item{"))
    }

    @Test
    fun testBatchSaveResultEqualityAndToView() {
        val result = BatchSaveResult(
            mapOf(AffectedTable.of(platformClassOf(CommonSqlBook::class)) to 1),
            listOf(BatchSaveResult.Item(mkBook(1L), mkBook(1L, "m")))
        )
        val view = result.toView(PlatformFunction { entity ->
            CommonSqlBookView(
                bookId = entity.bookId,
                bookName = entity.bookName,
                bookEdition = entity.bookEdition,
                bookDescription = entity.bookDescription
            )
        })
        assertEquals(1, view.viewItems.size)
        assertEquals("m", view.viewItems[0].modifiedView.bookName)
        assertTrue(view.viewItems[0].toString().startsWith("Item{"))
        assertTrue(view.toString().contains("BatchSaveResult.View"))
    }

    @Test
    fun testDeleteResultEqualityAndToString() {
        val map = mapOf(AffectedTable.of(platformClassOf(CommonSqlBook::class)) to 3)
        val a = DeleteResult(map)
        val b = DeleteResult(map)
        val c = DeleteResult(mapOf(AffectedTable.of(platformClassOf(CommonSqlBook::class)) to 4))
        assertEquals(3, a.totalAffectedRowCount)
        assertEquals(a, b)
        assertEquals(a.hashCode(), b.hashCode())
        assertNotEquals(a, c)
        assertSame(a, a)
        assertNotEquals<Any>(a, "x")
        assertTrue(a.toString().contains("tableAffectedRowCountMap"))
    }

    @Test
    fun testUpsertMaskCreationAndForbidBranches() {
        @Suppress("UNCHECKED_CAST")
        val type = platformClassOf(CommonSqlBook::class) as PlatformClass<CommonSqlBook>
        val mask = UpsertMask.of(type)
        assertSame(bookType(), mask.type)
        assertNull(mask.insertablePaths)
        assertNull(mask.updatablePaths)
        val forbidInsert = mask.forbidInsert()
        assertTrue(forbidInsert.insertablePaths!!.isEmpty())
        assertSame(forbidInsert, forbidInsert.forbidInsert())
        val forbidUpdate = mask.forbidUpdate()
        assertTrue(forbidUpdate.updatablePaths!!.isEmpty())
        assertSame(forbidUpdate, forbidUpdate.forbidUpdate())
        assertTrue(mask.addInsertableProp(CommonSqlBookProps.BOOK_NAME).insertablePaths!!.size == 1)
    }

    @Test
    fun testUpsertMaskKotlinExtensions() {
        val mask = UpsertMask.of<CommonSqlBook>(platformClassOf(CommonSqlBook::class) as PlatformClass<CommonSqlBook>)
        val insert = mask.addInsertableProp(CommonSqlBook::bookName)
        assertEquals(1, insert.insertablePaths!!.size)
        assertEquals(listOf(bookProp("bookName")), insert.insertablePaths!![0])
        val update = mask.addUpdatableProp(CommonSqlBook::bookEdition)
        assertEquals(1, update.updatablePaths!!.size)
        assertEquals(listOf(bookProp("bookEdition")), update.updatablePaths!![0])
        assertNull(insert.updatablePaths)
        assertNull(update.insertablePaths)
    }

    @Test
    fun testUpsertMaskPropAndPathValidation() {
        val mask = UpsertMask.of<CommonSqlBook>(platformClassOf(CommonSqlBook::class) as PlatformClass<CommonSqlBook>)
        assertFailsWith<IllegalArgumentException> { mask.addInsertablePath() }
        assertFailsWith<IllegalArgumentException> {
            mask.addInsertableProp(storeType().getProp("storeName"))
        }
        val added = mask.addInsertableProp(bookProp("bookName"))
        assertTrue(added.insertablePaths!!.isNotEmpty())
        assertFailsWith<IllegalArgumentException> {
            mask.addInsertablePath(storeType().getProp("storeName") as ImmutableProp)
        }
    }

    @Test
    fun testUpsertMaskToString() {
        val mask = UpsertMask.of<CommonSqlBook>(platformClassOf(CommonSqlBook::class) as PlatformClass<CommonSqlBook>)
            .addInsertableProp(CommonSqlBook::bookName)
            .addUpdatableProp(CommonSqlBook::bookEdition)
            .forbidUpdate()
        assertTrue(mask.toString().contains("UpsertMask {"))
        assertTrue(mask.toString().contains("insertablePaths"))
        assertTrue(mask.toString().contains("updatablePaths"))
        assertTrue(mask.toString().endsWith("}"))
    }

    @Test
    fun testKCacheDisableDsl() {
        val cfg = CacheDisableConfig()
        val dsl = KCacheDisableDsl(cfg)
        assertFalse(cfg.isDisableAll())
        dsl.disable(CommonSqlBook::class)
        assertEquals(setOf(bookType()), cfg.getDisabledTypes())
        dsl.disable(storeType())
        assertEquals(setOf(bookType(), storeType()), cfg.getDisabledTypes())
        dsl.disable(CommonSqlBook::bookName)
        assertEquals(setOf(bookProp("bookName")), cfg.getDisabledProps())
        dsl.disable(bookProp("bookEdition"))
        assertEquals(setOf(bookProp("bookName"), bookProp("bookEdition")), cfg.getDisabledProps())
        dsl.disableAll()
        assertTrue(cfg.isDisableAll())
    }
}
