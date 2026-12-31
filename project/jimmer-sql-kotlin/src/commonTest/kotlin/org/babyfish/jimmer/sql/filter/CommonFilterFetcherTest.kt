package org.babyfish.jimmer.sql.filter

import org.babyfish.jimmer.kt.new
import org.babyfish.jimmer.lang.Ref
import org.babyfish.jimmer.meta.ImmutableProp
import org.babyfish.jimmer.meta.ImmutablePropCategory
import org.babyfish.jimmer.meta.ImmutableType
import org.babyfish.jimmer.meta.TypedProp
import org.babyfish.jimmer.runtime.ImmutableSpi
import org.babyfish.jimmer.sql.ast.table.Props
import org.babyfish.jimmer.sql.cache.ParameterMaps
import org.babyfish.jimmer.compat.platformClassOf
import org.babyfish.jimmer.sql.fetcher.Fetchers
import org.babyfish.jimmer.sql.fetcher.Field
import org.babyfish.jimmer.sql.fetcher.FieldFilter
import org.babyfish.jimmer.sql.fetcher.IdOnlyFetchType
import org.babyfish.jimmer.sql.fetcher.ReferenceFetchType
import org.babyfish.jimmer.sql.fetcher.RecursionStrategy
import org.babyfish.jimmer.sql.fetcher.compiler.FetcherCompileException
import org.babyfish.jimmer.sql.fetcher.impl.ColumnAccessors
import org.babyfish.jimmer.sql.fetcher.impl.DefaultRecursionStrategy
import org.babyfish.jimmer.sql.fetcher.impl.FetchPath
import org.babyfish.jimmer.sql.fetcher.impl.FetchingCache
import org.babyfish.jimmer.sql.fetcher.impl.Ids
import org.babyfish.jimmer.sql.filter.impl.FilterWrapper
import org.babyfish.jimmer.sql.kt.common.model.CommonSqlBook
import org.babyfish.jimmer.sql.kt.common.model.CommonSqlBookProps
import org.babyfish.jimmer.sql.kt.common.model.CommonSqlBookState
import org.babyfish.jimmer.sql.kt.common.model.CommonSqlBookStore
import org.babyfish.jimmer.sql.kt.common.model.by
import org.babyfish.jimmer.sql.runtime.LogicalDeletedBehavior
import org.babyfish.jimmer.sql.ast.tuple.Tuple2
import org.babyfish.jimmer.sql.ast.tuple.Tuple3
import org.babyfish.jimmer.sql.ast.tuple.Tuple4
import org.babyfish.jimmer.sql.ast.tuple.Tuple5
import org.babyfish.jimmer.sql.ast.tuple.Tuple6
import org.babyfish.jimmer.sql.ast.tuple.Tuple7
import org.babyfish.jimmer.sql.ast.tuple.Tuple8
import org.babyfish.jimmer.sql.ast.tuple.Tuple9
import org.babyfish.jimmer.sql.runtime.TupleCreator
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertSame
import kotlin.test.assertTrue

private fun bookEntity(store: CommonSqlBookStore? = null, id: Long = 1L): CommonSqlBook =
    new(CommonSqlBook::class).by {
        bookId = id
        bookName = "book"
        bookEdition = 2
        bookDescription = "desc"
        bookState = CommonSqlBookState.ACTIVE
        this.store = store
    }

private fun bookStoreEntity(id: Long = 10L, name: String = "store"): CommonSqlBookStore =
    new(CommonSqlBookStore::class).by {
        storeId = id
        storeName = name
    }

private fun bookType(): ImmutableType = (bookEntity() as ImmutableSpi).__type()

private fun bookProp(name: String): ImmutableProp = bookType().getProp(name)

private object NoopFilter : Filter<Props> {
    override fun filter(args: FilterArgs<Props>?) {}
}

private class TestFilterWrapper(
    override val immutableType: ImmutableType,
    override val filterType: org.babyfish.jimmer.sql.compat.PlatformClass<*>,
    private val next: Any?
) : FilterWrapper {
    override fun unwrap(): Any? = next
}

class CommonFilterFetcherTest {

    @Test
    fun testSimpleFiltersRegisterByTypeAndClass() {
        val filters = SimpleFilters()
        assertNull(filters.getFilter(bookType()))
        assertNull(filters.getFilter(platformClassOf(CommonSqlBook::class)))
        filters.register(bookType(), NoopFilter)
        assertSame(NoopFilter, filters.getFilter(bookType()))
        assertSame(NoopFilter, filters.getFilter(platformClassOf(CommonSqlBook::class)))
        assertNull(filters.getFilter(bookType(), shardingOnly = true))
        assertNull(filters.getFilter(platformClassOf(CommonSqlBook::class), shardingOnly = true))
        assertNull(filters.getFilter(platformClassOf(CommonSqlBookStore::class)))
    }

    @Test
    fun testSimpleFiltersRegisterTargetByImmutableAndTypedProp() {
        val filters = SimpleFilters()
        val prop = bookProp("store")
        assertNull(filters.getTargetFilter(prop))
        filters.registerTarget(prop, NoopFilter)
        assertSame(NoopFilter, filters.getTargetFilter(prop))
        assertSame(NoopFilter, filters.getTargetFilter(prop, shardingOnly = false))
        assertNull(filters.getTargetFilter(prop, shardingOnly = true))

        val filters2 = SimpleFilters()
        filters2.registerTarget(CommonSqlBookProps.STORE, NoopFilter)
        assertSame(NoopFilter, filters2.getTargetFilter(prop))
        assertSame(NoopFilter, filters2.getTargetFilter(CommonSqlBookProps.STORE, shardingOnly = false))
    }

    @Test
    fun testSimpleFiltersLogicalDeletedFilter() {
        val filters = SimpleFilters()
        assertNull(filters.getLogicalDeletedFilter(bookType()))
        filters.registerLogicalDeleted(bookType(), NoopFilter)
        assertSame(NoopFilter, filters.getLogicalDeletedFilter(bookType()))
        assertNull(filters.getLogicalDeletedFilter((bookStoreEntity() as ImmutableSpi).__type()))
    }

    @Test
    fun testSimpleFiltersParameterMapRefs() {
        val filters = SimpleFilters()
        val map = ParameterMaps.of<String, Any>("tenant", "t1")
        val ref: Ref<org.babyfish.jimmer.sql.compat.PlatformSortedMap<String, Any>?> = Ref.of(map)
        assertNull(filters.getParameterMapRef(bookType()))
        assertNull(filters.getParameterMapRef(platformClassOf(CommonSqlBook::class)))
        filters.registerParameterMapRef(bookType(), ref)
        assertSame(ref, filters.getParameterMapRef(bookType()))
        assertSame(ref, filters.getParameterMapRef(platformClassOf(CommonSqlBook::class)))
        assertSame(map, filters.getParameterMapRef(bookType())?.value)

        val prop = bookProp("store")
        val targetRef: Ref<org.babyfish.jimmer.sql.compat.PlatformSortedMap<String, Any>?> = Ref.of(map)
        assertNull(filters.getTargetParameterMapRef(prop))
        filters.registerTargetParameterMapRef(prop, targetRef)
        assertSame(targetRef, filters.getTargetParameterMapRef(prop))
        assertSame(targetRef, filters.getTargetParameterMapRef(CommonSqlBookProps.STORE))
    }

    @Test
    fun testSimpleFiltersBehaviorsDefaultAndFallback() {
        val filters = SimpleFilters()
        assertEquals(LogicalDeletedBehavior.DEFAULT, filters.getBehavior(bookType()))
        assertEquals(LogicalDeletedBehavior.DEFAULT, filters.getBehavior(bookProp("bookName")))
        filters.registerBehavior(bookType(), LogicalDeletedBehavior.REVERSED)
        assertEquals(LogicalDeletedBehavior.REVERSED, filters.getBehavior(bookType()))
        assertEquals(LogicalDeletedBehavior.REVERSED, filters.getBehavior(bookProp("bookName")))
        filters.registerBehavior(bookProp("bookName"), LogicalDeletedBehavior.IGNORED)
        assertEquals(LogicalDeletedBehavior.IGNORED, filters.getBehavior(bookProp("bookName")))
        assertEquals(LogicalDeletedBehavior.REVERSED, filters.getBehavior(bookProp("bookEdition")))
    }

    @Test
    fun testFilterWrapperUnwrapChain() {
        val inner = Any()
        val wrapper1 = TestFilterWrapper(bookType(), org.babyfish.jimmer.sql.compat.platformClassOf(CommonSqlBook::class), null)
        assertSame(wrapper1, FilterWrapper.unwrap(wrapper1))
        val wrapper2 = TestFilterWrapper(bookType(), org.babyfish.jimmer.sql.compat.platformClassOf(CommonSqlBook::class), wrapper1)
        assertSame(wrapper1, FilterWrapper.unwrap(wrapper2))
        val wrapper3 = TestFilterWrapper(bookType(), org.babyfish.jimmer.sql.compat.platformClassOf(CommonSqlBook::class), wrapper2)
        assertSame(wrapper1, FilterWrapper.unwrap(wrapper3))
        val wrapper4 = TestFilterWrapper(bookType(), org.babyfish.jimmer.sql.compat.platformClassOf(CommonSqlBook::class), inner)
        assertSame(inner, FilterWrapper.unwrap(wrapper4))
        assertNull(FilterWrapper.unwrap(null))
        assertSame(inner, FilterWrapper.unwrap(inner))
    }

    @Test
    fun testFilterWrapperProperties() {
        val wrapper = TestFilterWrapper(bookType(), org.babyfish.jimmer.sql.compat.platformClassOf(CommonSqlBook::class), null)
        assertSame(bookType(), wrapper.immutableType)
        assertEquals(org.babyfish.jimmer.sql.compat.platformClassOf(CommonSqlBook::class), wrapper.filterType)
    }

    @Test
    fun testShardingFilterAndCacheableFilterContracts() {
        val cacheable = object : ShardingCacheableFilter<Props> {
            override val parameters: org.babyfish.jimmer.sql.compat.PlatformSortedMap<String, Any>? = null
            override fun isAffectedBy(e: org.babyfish.jimmer.sql.event.EntityEvent<*>): Boolean = true
            override fun filter(args: FilterArgs<Props>?) {}
        }
        assertTrue(cacheable is ShardingCacheableFilter<*>)
        assertTrue(cacheable is ShardingFilter<*>)
        assertTrue(cacheable is CacheableFilter<*>)
        assertTrue(cacheable.isAffectedBy(
            org.babyfish.jimmer.sql.event.EntityEvent.evict<Any>(bookType(), 1L, null, null)
        ))
    }

    @Test
    fun testFetcherFactoryBasicShape() {
        val fetcher = Fetchers.of<CommonSqlBook>(bookType())
        assertSame(bookType(), fetcher.immutableType)
        assertEquals(org.babyfish.jimmer.sql.compat.platformClassOf(CommonSqlBook::class), fetcher.javaClass)
        assertTrue(fetcher.fieldMap.isEmpty())
        assertEquals("${bookType()}{}", fetcher.toString())
        assertTrue(fetcher.toString(multiLine = true).startsWith("${bookType()}{"))
    }

    @Test
    fun testFetcherAllFields() {
        val fetcher = Fetchers.of<CommonSqlBook>(bookType())
        val scalars = fetcher.allScalarFields()
        assertEquals(
            setOf("bookId", "bookName", "bookEdition", "bookDescription", "bookState"),
            scalars.fieldMap.keys
        )
        assertFalse(scalars.fieldMap.containsKey("store"))

        val refs = fetcher.allReferenceFields()
        assertEquals(setOf("store"), refs.fieldMap.keys)

        val table = fetcher.allTableFields()
        assertEquals(setOf("bookId", "bookName", "bookEdition", "bookDescription", "bookState", "store"), table.fieldMap.keys)
        assertTrue(fetcher.fieldMap.isEmpty())
    }

    @Test
    fun testFetcherAddAndRemoveImmutability() {
        val base = Fetchers.of<CommonSqlBook>(bookType())
        val withName = base.add("bookName")
        assertTrue(withName.fieldMap.containsKey("bookName"))
        assertFalse(base.fieldMap.containsKey("bookName"))
        val withBoth = withName.add("bookEdition")
        assertTrue(withBoth.fieldMap.containsKey("bookName"))
        assertTrue(withBoth.fieldMap.containsKey("bookEdition"))
        assertFalse(withName.fieldMap.containsKey("bookEdition"))
        val removed = withBoth.remove("bookName")
        assertFalse(removed.fieldMap.containsKey("bookName"))
        assertTrue(withBoth.fieldMap.containsKey("bookName"))
        assertSame(withBoth, withBoth.remove("missing"))
        assertSame(withBoth, withBoth.remove(null))
    }

    @Test
    fun testFetcherAddNullAndUnknownPropErrors() {
        val fetcher = Fetchers.of<CommonSqlBook>(bookType())
        assertFailsWith<IllegalArgumentException> { fetcher.add(null) }
        assertFailsWith<IllegalArgumentException> { fetcher.add("missing") }
        assertFailsWith<IllegalArgumentException> { fetcher.add("missing", null as org.babyfish.jimmer.sql.fetcher.Fetcher<*>?) }
        assertFailsWith<IllegalArgumentException> { fetcher.addRecursion(null, null) }
    }

    @Test
    fun testFetcherSimpleAndReferenceFieldProperties() {
        val fetcher = Fetchers.of<CommonSqlBook>(bookType())
            .add("bookName")
            .add("store", Fetchers.of<CommonSqlBookStore>((bookStoreEntity() as ImmutableSpi).__type()).add("storeName"))
        val name = fetcher.fieldMap.getValue("bookName")
        assertTrue(name.isSimpleField)
        assertFalse(name.isImplicit)
        assertFalse(name.isRawId)
        assertEquals(0, name.batchSize)
        assertEquals(Int.MAX_VALUE, name.limit)
        assertEquals(0, name.offset)
        assertEquals(ReferenceFetchType.AUTO, name.fetchType)
        assertNull(name.filter)
        assertNull(name.recursionStrategy)
        assertEquals(bookType(), name.entityType)
        assertNull(name.childFetcher)
        assertSame(name, name.resolveRecursion())

        val store = fetcher.fieldMap.getValue("store")
        assertNotNull(store.childFetcher)
        assertSame(store.childFetcher, store.getChildFetcher(true))
        assertEquals("store", store.prop.name)
    }

    @Test
    fun testFetcherIdOnlyReferenceTypes() {
        val fetcher = Fetchers.of<CommonSqlBook>(bookType())
        val defaultField = fetcher.add("store", IdOnlyFetchType.DEFAULT).fieldMap.getValue("store")
        assertFalse(defaultField.isRawId)
        val rawField = fetcher.add("store", IdOnlyFetchType.RAW).fieldMap.getValue("store")
        assertTrue(rawField.isRawId)
        assertNull(rawField.childFetcher)
    }

    @Test
    fun testFetcherLoaderBlockConfig() {
        var filterApplied = false
        val fetcher = Fetchers.of<CommonSqlBook>(bookType()).add("store", null) { config ->
            config.filter(FieldFilter { filterApplied = true })
            config.batch(50)
        }
        val field = fetcher.fieldMap.getValue("store")
        assertNotNull(field.filter)
        assertFalse(filterApplied)
        assertEquals(50, field.batchSize)
        assertEquals(Int.MAX_VALUE, field.limit)
        assertEquals(0, field.offset)
        assertEquals(ReferenceFetchType.AUTO, field.fetchType)
    }

    @Test
    fun testFetcherLoaderBlockValidation() {
        val fetcher = Fetchers.of<CommonSqlBook>(bookType())
        assertFailsWith<IllegalArgumentException> {
            fetcher.add("store", null) { config -> config.batch(-1) }
        }
    }

    @Test
    fun testFetcherLoaderBlockFilterConfig() {
        val fetcher = Fetchers.of<CommonSqlBook>(bookType()).add("store", null) { config ->
            @Suppress("UNCHECKED_CAST")
            val typed = config as org.babyfish.jimmer.sql.fetcher.FieldConfig<CommonSqlBook, org.babyfish.jimmer.sql.ast.table.Table<CommonSqlBook>>
            typed.filter(FieldFilter { })
        }
        val filter = fetcher.fieldMap.getValue("store").filter
        assertNotNull(filter)
        assertTrue(fetcher.fieldMap.getValue("store").filter === filter)
    }

    @Test
    fun testFetcherRecursionDefault() {
        val fetcher = Fetchers.of<CommonSqlBook>(bookType())
        val recursive = fetcher.addRecursion("store", null)
        val field = recursive.fieldMap.getValue("store")
        val strategy = field.recursionStrategy
        assertTrue(strategy is DefaultRecursionStrategy<*>)
        assertEquals(2, (strategy as DefaultRecursionStrategy<*>).getDepth())
        assertSame(fetcher, field.childFetcher)
        assertEquals(fetcher, field.getChildFetcher(true))
    }

    @Test
    fun testFetcherToStringMultiLine() {
        val fetcher = Fetchers.of<CommonSqlBook>(bookType())
            .add("bookName")
            .add("store", Fetchers.of<CommonSqlBookStore>((bookStoreEntity() as ImmutableSpi).__type()).add("storeName"))
        val single = fetcher.toString(false)
        val multi = fetcher.toString(true)
        assertTrue(single.contains("bookName"))
        assertTrue(single.contains("store"))
        assertTrue(multi.contains("\n"))
        assertTrue(multi.contains("bookName"))
        assertTrue(multi.contains("storeName"))
    }

    @Test
    fun testFetcherEnumsAndExceptions() {
        assertEquals(
            listOf("AUTO", "SELECT", "JOIN_IF_NO_CACHE", "JOIN_ALWAYS"),
            ReferenceFetchType.entries.map { it.name }
        )
        assertEquals(listOf("DEFAULT", "RAW"), IdOnlyFetchType.entries.map { it.name })
        val e1 = FetcherCompileException("bad", 1, 2)
        assertEquals("Cannot compile fetcher(line: 1, position: 2): bad", e1.message)
        val e2 = FetcherCompileException.CodeBasedFilterException("bad", 2, 3)
        assertTrue(e2 is FetcherCompileException)
        val cause = IllegalStateException("c")
        val e3 = FetcherCompileException("bad", cause, 3, 4)
        assertSame(cause, e3.cause)
        val e4 = FetcherCompileException.CodeBasedRecursionException("bad", 4, 5)
        assertTrue(e4 is FetcherCompileException)
    }

    @Test
    fun testRecursionStrategyArgsToString() {
        val args = RecursionStrategy.Args("entity", 4)
        assertEquals("Args{entity=entity, depth=4}", args.toString())
        assertEquals("entity", args.entity)
        assertEquals(4, args.depth)
    }

    @Test
    fun testFetchPathDeduplicationAndFormatting() {
        val parent = FetchPath.of(null, bookProp("store"))
        assertEquals("store", parent.toString())
        assertSame(parent, FetchPath.of(parent, bookProp("store")))
        val child = FetchPath.of(parent, bookProp("bookName"))
        assertEquals("store.bookName", child.toString())
        assertSame(parent, child.parent)
        assertEquals(bookProp("bookName"), child.prop)
        assertTrue(parent != child)
        assertEquals(parent.hashCode(), FetchPath.of(null, bookProp("store")).hashCode())
    }

    @Test
    fun testIdsIdOf() {
        assertNull(Ids.idOf(null))
        val store = bookStoreEntity(42L)
        assertEquals(42L, Ids.idOf(store as ImmutableSpi))
        assertEquals(1L, Ids.idOf(bookEntity() as ImmutableSpi))
    }

    @Test
    fun testFetchingCachePutGetNullAndKeySeparation() {
        val fetcher = Fetchers.of<CommonSqlBook>(bookType()).add("store")
        val field = fetcher.fieldMap.getValue("store")
        val cache = FetchingCache()
        assertNull(cache.get(field, "k"))
        cache.put(field, "k", "value")
        assertEquals("value", cache.get(field, "k"))
        cache.put(field, "k", null)
        assertNull(cache.get(field, "k"))
        cache.put(field, "k2", "v2")
        assertEquals("v2", cache.get(field, "k2"))
        assertEquals("x", FetchingCache.unwrap("x"))
        assertNull(FetchingCache.unwrap(null))
    }

    @Test
    fun testFetchingCacheCreateKeyForReference() {
        val store = bookStoreEntity(42L)
        val fetcher = Fetchers.of<CommonSqlBook>(bookType()).add("store")
        val field = fetcher.fieldMap.getValue("store")
        val cache = FetchingCache()
        val owner = bookEntity(store)
        val key = cache.createKey(field, owner as ImmutableSpi)
        cache.put(field, key, "v")
        assertEquals("v", cache.get(field, key))
        val other = bookEntity(bookStoreEntity(43L), id = 2L)
        val key2 = cache.createKey(field, other as ImmutableSpi)
        assertNull(cache.get(field, key2))
    }

    @Test
    fun testFetchingCacheFieldResolutionEquality() {
        val fetcher = Fetchers.of<CommonSqlBook>(bookType()).add("bookName")
        val field = fetcher.fieldMap.getValue("bookName")
        val cache = FetchingCache()
        cache.put(field, "k", "v")
        assertEquals("v", cache.get(field.resolveRecursion(), "k"))
    }

    @Test
    fun testColumnAccessorsGetArraysAndNull() {
        assertNull(ColumnAccessors.get(null, 0, null))
        val creator = TupleCreator<String> { args -> "${args[0]}:${args[1]}" }
        val row = arrayOf<Any?>("a", "b")
        assertEquals("a", ColumnAccessors.get(row, 0, creator))
        assertEquals("b", ColumnAccessors.get(row, 1, creator))
        val entity = bookEntity()
        assertSame(entity, ColumnAccessors.get(entity, 0, null))
        assertFailsWith<IllegalArgumentException> { ColumnAccessors.get(entity, 1, null) }
        assertFailsWith<AssertionError> { ColumnAccessors.get("not a row", 0, null) }
    }

    @Test
    fun testColumnAccessorsGetTuples() {
        val tuple2 = Tuple2("a", "b")
        assertEquals("a", ColumnAccessors.get(tuple2, 0, null))
        assertEquals("b", ColumnAccessors.get(tuple2, 1, null))
        assertFailsWith<IllegalArgumentException> { ColumnAccessors.get(tuple2, 2, null) }
        val tuple3 = Tuple3(1, 2, 3)
        assertEquals(3, ColumnAccessors.get(tuple3, 2, null))
        val tuple4 = Tuple4(1, 2, 3, 4)
        assertEquals(4, ColumnAccessors.get(tuple4, 3, null))
        val tuple5 = Tuple5(1, 2, 3, 4, 5)
        assertEquals(5, ColumnAccessors.get(tuple5, 4, null))
        val tuple6 = Tuple6(1, 2, 3, 4, 5, 6)
        assertEquals(6, ColumnAccessors.get(tuple6, 5, null))
        val tuple7 = Tuple7(1, 2, 3, 4, 5, 6, 7)
        assertEquals(7, ColumnAccessors.get(tuple7, 6, null))
        val tuple8 = Tuple8(1, 2, 3, 4, 5, 6, 7, 8)
        assertEquals(8, ColumnAccessors.get(tuple8, 7, null))
        val tuple9 = Tuple9(1, 2, 3, 4, 5, 6, 7, 8, 9)
        assertEquals(9, ColumnAccessors.get(tuple9, 8, null))
        assertFailsWith<IllegalArgumentException> { ColumnAccessors.get(tuple9, 9, null) }
    }

    @Test
    fun testColumnAccessorsSetArraysAndImmutable() {
        assertNull(ColumnAccessors.set(null, mapOf(0 to "x"), null))
        val creator = TupleCreator<String> { args -> "${args[0]}:${args[1]}" }
        val args = arrayOf("a", "b")
        assertEquals("c:b", ColumnAccessors.set(args, mapOf(0 to "c"), creator))
        assertEquals("c", args[0])
        assertEquals("value", ColumnAccessors.set(bookEntity(), mapOf(0 to "value"), null))
        assertFailsWith<IllegalArgumentException> {
            ColumnAccessors.set(bookEntity(), mapOf(1 to "value"), null)
        }
        assertFailsWith<IllegalArgumentException> {
            ColumnAccessors.set(bookEntity(), mapOf(0 to "a", 1 to "b"), null)
        }
        assertFailsWith<AssertionError> { ColumnAccessors.set("x", mapOf(0 to "v"), null) }
    }

    @Test
    fun testColumnAccessorsSetTuples() {
        assertEquals(Tuple2("x", "b"), ColumnAccessors.set(Tuple2("a", "b"), mapOf(0 to "x"), null))
        assertEquals(Tuple2("a", "y"), ColumnAccessors.set(Tuple2("a", "b"), mapOf(1 to "y"), null))
        assertEquals(Tuple3("a", "y", "c"), ColumnAccessors.set(Tuple3("a", "b", "c"), mapOf(1 to "y"), null))
        assertEquals(Tuple4(1, 2, 3, 9), ColumnAccessors.set(Tuple4(1, 2, 3, 4), mapOf(3 to 9), null))
        assertEquals(Tuple5(1, 2, 3, 4, 9), ColumnAccessors.set(Tuple5(1, 2, 3, 4, 5), mapOf(4 to 9), null))
        assertEquals(Tuple6(1, 2, 3, 4, 5, 9), ColumnAccessors.set(Tuple6(1, 2, 3, 4, 5, 6), mapOf(5 to 9), null))
        assertEquals(Tuple7(1, 2, 3, 4, 5, 6, 9), ColumnAccessors.set(Tuple7(1, 2, 3, 4, 5, 6, 7), mapOf(6 to 9), null))
        assertEquals(Tuple8(1, 2, 3, 4, 5, 6, 7, 9), ColumnAccessors.set(Tuple8(1, 2, 3, 4, 5, 6, 7, 8), mapOf(7 to 9), null))
        assertEquals(Tuple9(1, 2, 3, 4, 5, 6, 7, 8, 9), ColumnAccessors.set(Tuple9(1, 2, 3, 4, 5, 6, 7, 8, 0), mapOf(8 to 9), null))
    }
}
