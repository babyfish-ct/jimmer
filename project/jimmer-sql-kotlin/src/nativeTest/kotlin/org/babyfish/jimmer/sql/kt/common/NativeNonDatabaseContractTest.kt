package org.babyfish.jimmer.sql.kt.common

import org.babyfish.jimmer.lang.Ref
import org.babyfish.jimmer.meta.ImmutableProp
import org.babyfish.jimmer.meta.ImmutablePropCategory
import org.babyfish.jimmer.meta.ImmutableType
import org.babyfish.jimmer.meta.PropId
import org.babyfish.jimmer.runtime.DraftContext
import org.babyfish.jimmer.runtime.DraftSpi
import org.babyfish.jimmer.runtime.ImmutableSpi
import org.babyfish.jimmer.sql.ast.impl.util.ArrayUtils
import org.babyfish.jimmer.sql.cache.CacheAbandonedCallback
import org.babyfish.jimmer.sql.cache.CacheAbandonedCallbackForLog
import org.babyfish.jimmer.sql.cache.CacheDisableConfig
import org.babyfish.jimmer.sql.ast.impl.mutation.EmbeddableObjects
import org.babyfish.jimmer.sql.ast.impl.mutation.MutationKeys
import org.babyfish.jimmer.sql.ast.mutation.AffectedTable
import org.babyfish.jimmer.sql.cache.CompositeCacheAbandonedCallback
import org.babyfish.jimmer.sql.compat.immutableTypeOf
import org.babyfish.jimmer.sql.compat.platformClassIsArray
import org.babyfish.jimmer.sql.compat.platformClassOf
import org.babyfish.jimmer.sql.compat.platformClassSimpleName
import org.babyfish.jimmer.sql.event.AssociationEvent
import org.babyfish.jimmer.sql.event.binlog.impl.MiddleRow
import org.babyfish.jimmer.sql.fetcher.Fetchers
import org.babyfish.jimmer.sql.filter.Filter
import org.babyfish.jimmer.sql.filter.FilterArgs
import org.babyfish.jimmer.sql.filter.SimpleFilters
import org.babyfish.jimmer.sql.ast.table.Props
import org.babyfish.jimmer.sql.runtime.LogicalDeletedBehavior
import org.babyfish.jimmer.sql.fetcher.impl.ColumnAccessors
import org.babyfish.jimmer.sql.fetcher.impl.FetcherWriter
import org.babyfish.jimmer.sql.fetcher.impl.FetchingCache
import org.babyfish.jimmer.sql.fetcher.impl.Ids
import org.babyfish.jimmer.sql.event.AssociationListener
import org.babyfish.jimmer.sql.event.EntityListener
import org.babyfish.jimmer.sql.event.impl.TriggersImpl
import org.babyfish.jimmer.sql.event.impl.EvictContext
import org.babyfish.jimmer.sql.exception.SaveErrorCode
import org.babyfish.jimmer.sql.event.ChangedRef
import org.babyfish.jimmer.sql.event.EntityEvent
import org.babyfish.jimmer.sql.runtime.ExceptionTranslator
import org.babyfish.jimmer.sql.runtime.ExecutionPurpose
import org.babyfish.jimmer.sql.runtime.ExecutorContext
import org.babyfish.jimmer.sql.runtime.Executor
import org.babyfish.jimmer.sql.runtime.SqlClientImplementor
import org.babyfish.jimmer.sql.runtime.SqlFunction
import kotlin.reflect.KClass
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertSame
import kotlin.test.assertTrue

private class RegisteredSqlEntity

private class NativeFakeType(
    private val displayName: String,
    override val kotlinClass: KClass<*>
) : ImmutableType {

    private val propMap = linkedMapOf<String, ImmutableProp>()
    private var idPropField: ImmutableProp? = null

    override val version: String = "1"
    override val superTypes: Set<ImmutableType> get() = emptySet()
    override val draftFactory: ((DraftContext?, Any?) -> DraftSpi)? = null
    override val props: Map<String, ImmutableProp> get() = propMap
    override val idProp: ImmutableProp get() = idPropField ?: error("No id property")
    override val versionProp: ImmutableProp? = null
    override val declaredProps: Map<String, ImmutableProp> get() = propMap
    override val allTypes: Set<ImmutableType> get() = setOf(this)
    override val directDerivedTypes: Set<ImmutableType> get() = emptySet()
    override val allDerivedTypes: Set<ImmutableType> get() = emptySet()
    override val isEntity: Boolean = true
    override val isInstantiable: Boolean = true
    override val isMappedSuperclass: Boolean = false
    override val isEmbeddable: Boolean = false
    override val immutableAnnotation: Annotation? = null

    fun addProp(prop: ImmutableProp, isId: Boolean = false) {
        propMap[prop.name] = prop
        if (isId) {
            idPropField = prop
        }
    }

    override fun toString(): String = displayName
}

private class NativeFakeProp(
    override val declaringType: ImmutableType,
    override val name: String,
    override val id: PropId,
    override val category: ImmutablePropCategory = ImmutablePropCategory.SCALAR,
    override val elementClass: KClass<*> = String::class,
    override val targetType: ImmutableType = declaringType,
    override val isNullable: Boolean = false,
    override val isId: Boolean = false,
    private val middleTableDefinition: Boolean = false
) : ImmutableProp {

    override val mappedBy: ImmutableProp? = null
    override val isMiddleTableDefinition: Boolean get() = middleTableDefinition

    override fun toString(): String = name
}

private class NativeFakeEntity(
    private val type: ImmutableType,
    private val values: Map<PropId, Any?>
) : ImmutableSpi {

    override fun __isLoaded(prop: PropId): Boolean = values.containsKey(prop)
    override fun __isLoaded(prop: String): Boolean = type.props[prop]?.let { values.containsKey(it.id) } ?: false
    override fun __isVisible(prop: PropId): Boolean = true
    override fun __isVisible(prop: String): Boolean = true
    override fun __get(prop: PropId): Any? = values[prop]
    override fun __get(prop: String): Any? = type.props[prop]?.let { values[it.id] }
    override fun __hashCode(shallow: Boolean): Int = values.hashCode()
    override fun __equals(obj: Any?, shallow: Boolean): Boolean = this === obj
    override fun __type(): ImmutableType = type
}

private class FakeEntitySource(
    val type: NativeFakeType,
    val idProp: NativeFakeProp,
    val nameProp: NativeFakeProp
)

private fun sourceEntityType(): FakeEntitySource {
    val type = NativeFakeType("Source", String::class)
    val idProp = NativeFakeProp(type, "id", PropId.byIndex(0), ImmutablePropCategory.SCALAR)
    type.addProp(idProp, true)
    val nameProp = NativeFakeProp(type, "name", PropId.byIndex(1), ImmutablePropCategory.SCALAR)
    type.addProp(nameProp)
    return FakeEntitySource(type, idProp, nameProp)
}

private class RecordingCallback : CacheAbandonedCallback {
    val events = mutableListOf<Pair<ImmutableProp, CacheAbandonedCallback.Reason>>()

    override fun abandoned(prop: ImmutableProp, reason: CacheAbandonedCallback.Reason) {
        events += prop to reason
    }
}

class NativeNonDatabaseContractTest {

    @Test
    fun testEntityEventEvict() {
        val source = sourceEntityType()
        val event = EntityEvent.evict<Any>(source.type, "1", null, "evict")
        assertTrue(event.isEvict)
        assertEquals("1", event.id)
        assertSame(source.type, event.immutableType)
        assertEquals(setOf(source.type), event.affectedTypes)
        assertEquals(EntityEvent.Type.EVICT, event.type)
        assertEquals(null, event.connection)
        assertEquals("evict", event.reason)
        assertEquals(EntityEvent.evict<Any>(source.type, "1", null, "evict"), event)
        assertFailsWith<IllegalStateException> { event.oldEntity }
        assertFailsWith<IllegalStateException> { event.newEntity }
        assertFailsWith<IllegalStateException> { event.getChangedRef<Any?>(source.nameProp) }
        assertFailsWith<IllegalStateException> { event.getUnchangedRef<Any?>(source.nameProp) }
    }

    @Test
    fun testEntityEventInsertAndUpdate() {
        val source = sourceEntityType()
        val inserted = NativeFakeEntity(
            source.type,
            mapOf(
                source.idProp.id to "1",
                source.nameProp.id to "new"
            )
        )
        val insertEvent = EntityEvent(inserted, null, null, "insert")
        assertEquals(EntityEvent.Type.DELETE, insertEvent.type)

        val insertEvent2 = EntityEvent<NativeFakeEntity>(null, inserted, null, "insert")
        assertFalse(insertEvent2.isEvict)
        assertEquals(EntityEvent.Type.INSERT, insertEvent2.type)
        assertNull(insertEvent2.oldEntity)
        assertSame(inserted, insertEvent2.newEntity)
        val insertChanged = insertEvent2.getChangedRef<String>(source.nameProp)
        assertEquals("new", insertChanged!!.newValue)
        assertNull(insertChanged.oldValue)
        val insertUnchanged = insertEvent2.getUnchangedRef<String>(source.nameProp)
        assertEquals("new", insertUnchanged!!.value)

        val oldEntity = NativeFakeEntity(
            source.type,
            mapOf(
                source.idProp.id to "1",
                source.nameProp.id to "old"
            )
        )
        val newEntity = NativeFakeEntity(
            source.type,
            mapOf(
                source.idProp.id to "1",
                source.nameProp.id to "new"
            )
        )
        val updateEvent = EntityEvent(oldEntity, newEntity, null, "update")
        assertEquals(EntityEvent.Type.UPDATE, updateEvent.type)
        assertTrue(updateEvent.isChanged(source.nameProp))
        assertFalse(updateEvent.isChanged(source.idProp))
        val updateChanged = updateEvent.getChangedRef<String>(source.nameProp)!!
        assertEquals("old", updateChanged.oldValue)
        assertEquals("new", updateChanged.newValue)
        assertEquals(updateChanged, updateEvent.getChangedRef<String>(source.nameProp))
        assertEquals("1", updateEvent.getUnchangedRef<String>(source.idProp)!!.value)
        assertNull(updateEvent.getUnchangedRef<String>(source.nameProp))
        assertEquals("1", updateEvent.getUnchangedValue<String>(source.idProp))
        assertFailsWith<IllegalArgumentException> {
            updateEvent.getUnchangedValue<String>(source.nameProp)
        }
        assertEquals("1", updateEvent.id)
        assertEquals("update", updateEvent.reason)
    }

    @Test
    fun testAssociationEvent() {
        val source = sourceEntityType()
        val target = NativeFakeType("Target", String::class)
        val targetId = NativeFakeProp(target, "id", PropId.byIndex(0), ImmutablePropCategory.SCALAR)
        target.addProp(targetId, true)
        val association = NativeFakeProp(
            source.type,
            "target",
            PropId.byIndex(2),
            ImmutablePropCategory.REFERENCE,
            String::class,
            target
        )
        source.type.addProp(association)

        val evict = AssociationEvent(association, "1", null, "r")
        assertTrue(evict.isEvict)
        assertEquals(AssociationEvent.Type.EVICT, evict.type)
        assertEquals("1", evict.sourceId)
        assertSame(association, evict.immutableProp)
        assertTrue(evict.isChanged(association))
        assertFalse(evict.isChanged(source.nameProp))
        assertEquals("r", evict.reason)
        assertNull(evict.connection)
        assertFailsWith<IllegalStateException> { evict.detachedTargetId }
        assertFailsWith<IllegalStateException> { evict.attachedTargetId }

        val attach = AssociationEvent(association, "1", null, "2", null, "r")
        assertEquals(AssociationEvent.Type.ATTACH, attach.type)
        assertNull(attach.detachedTargetId)
        assertEquals("2", attach.attachedTargetId)
        val detach = AssociationEvent(association, "1", "2", null, null, "r")
        assertEquals(AssociationEvent.Type.DETACH, detach.type)
        assertEquals("2", detach.detachedTargetId)
        assertNull(detach.attachedTargetId)
        val replace = AssociationEvent(association, "1", "2", "3", null, "r")
        assertEquals(AssociationEvent.Type.REPLACE, replace.type)
        assertEquals("2", replace.detachedTargetId)
        assertEquals("3", replace.attachedTargetId)
        assertEquals(replace, AssociationEvent(association, "1", "2", "3", null, "r"))
        assertEquals(
            AssociationEvent(association, "1", "2", "3", null, "r").hashCode(),
            replace.hashCode()
        )
    }

    @Test
    fun testChangedRefToIdRef() {
        val source = sourceEntityType()
        val oldEntity = NativeFakeEntity(source.type, mapOf(source.idProp.id to "1"))
        val newEntity = NativeFakeEntity(source.type, mapOf(source.idProp.id to "2"))
        val idRef = ChangedRef(oldEntity, newEntity).toIdRef<String>()
        assertEquals("1", idRef.oldValue)
        assertEquals("2", idRef.newValue)
    }

    @Test
    fun testCompositeCacheAbandonedCallback() {
        val source = sourceEntityType()
        val a = RecordingCallback()
        val b = RecordingCallback()
        assertNull(CompositeCacheAbandonedCallback.combine(listOf(null, null)))
        assertSame(a, CompositeCacheAbandonedCallback.combine(listOf(a, a)))

        val combined = CompositeCacheAbandonedCallback.combine(listOf(a, b))!!
        assertTrue(combined is CompositeCacheAbandonedCallback)
        combined.abandoned(source.nameProp, CacheAbandonedCallback.Reason.FIELD_FILTER_USED)
        assertEquals(
            listOf<Pair<ImmutableProp, CacheAbandonedCallback.Reason>>(
                source.nameProp to CacheAbandonedCallback.Reason.FIELD_FILTER_USED
            ),
            a.events
        )
        assertEquals(a.events, b.events)
        assertEquals(combined, CompositeCacheAbandonedCallback(listOf(a, b)))
        assertEquals(
            CompositeCacheAbandonedCallback(listOf(a, b)).hashCode(),
            combined.hashCode()
        )
    }

    @Test
    fun testCacheDisableConfig() {
        val source = sourceEntityType()
        val config = CacheDisableConfig()
        assertFalse(config.isDisableAll())
        config.disable(source.nameProp)
        config.disable(source.idProp)
        assertEquals(setOf(source.nameProp, source.idProp), config.getDisabledProps())
        assertTrue(config.getDisabledTypes().isEmpty())
        config.disable(source.type)
        assertEquals(setOf(source.type), config.getDisabledTypes())
        config.disableAll()
        assertTrue(config.isDisableAll())
    }

    @Test
    fun testSqlFunctionApply() {
        val function = SqlFunction<String, Int> { value, _ -> value.length }
        assertEquals(3, function.apply("abc", Executor.Args()))
    }
    @Test
    fun testAffectedTableAndCompat() {
        val source = sourceEntityType()
        val entity = AffectedTable.of(source.type) as AffectedTable.Entity
        assertSame(source.type, entity.type)
        assertEquals("TableOf(${source.type})", entity.toString())
        assertEquals(entity, AffectedTable.of(source.type))
        assertEquals(entity.hashCode(), AffectedTable.of(source.type).hashCode())

        val middleProp = NativeFakeProp(
            source.type,
            "middle",
            PropId.byIndex(3),
            ImmutablePropCategory.REFERENCE_LIST,
            String::class,
            source.type,
            false,
            false,
            true
        )
        val middle = AffectedTable.of(middleProp) as AffectedTable.Middle
        assertSame(middleProp, middle.prop)
        assertEquals("Middle table of($middleProp)", middle.toString())
        assertEquals(middle, AffectedTable.of(middleProp))
        assertEquals(middle.hashCode(), AffectedTable.of(middleProp).hashCode())
        assertFailsWith<IllegalArgumentException> { AffectedTable.of(source.idProp) }
        assertFailsWith<IllegalArgumentException> { AffectedTable.of("unknown") }

        val registered = ImmutableType.newBuilder("1", RegisteredSqlEntity::class)
            .id(0, "id", Long::class)
            .build()
        val jClass = platformClassOf(RegisteredSqlEntity::class)
        assertEquals(RegisteredSqlEntity::class.qualifiedName, jClass.getName())
        assertEquals(RegisteredSqlEntity::class.simpleName, platformClassSimpleName(jClass))
        assertTrue(jClass.isInstance(RegisteredSqlEntity()))
        assertFalse(platformClassIsArray(jClass))
        assertSame(registered, immutableTypeOf(jClass))
        assertEquals("TableOf($registered)", AffectedTable.of(jClass).toString())
    }

    @Test
    fun testExceptionTranslatorCompositionAndLogCallback() {
        val args = object : ExceptionTranslator.Args {
            override fun sqlClient(): SqlClientImplementor = object : SqlClientImplementor {}
            override fun sql(): String = "select 1"
            override fun purpose(): ExecutionPurpose = ExecutionPurpose.QUERY
            override fun ctx(): ExecutorContext? = null
        }
        val first = ExceptionTranslator<Exception> { e, _ ->
            if (e.message == "a") IllegalArgumentException("b") else null
        }
        val second = ExceptionTranslator<Exception> { e, _ ->
            if (e.message == "b") IllegalStateException("c") else null
        }
        val combined = ExceptionTranslator.of(listOf(first, second))!!
        assertEquals("c", combined.translate(IllegalArgumentException("a"), args)!!.message)
        assertEquals("none", combined.translate(IllegalArgumentException("none"), args)!!.message)
        assertNull(ExceptionTranslator.of(null))
        assertNull(ExceptionTranslator.of(emptyList()))

        val callback = CacheAbandonedCallback.log()
        callback.abandoned(sourceEntityType().nameProp, CacheAbandonedCallback.Reason.FIELD_FILTER_USED)
    }

    @Test
    fun testNativeConvertersAndSaveErrorCode() {
        assertEquals(true, org.babyfish.jimmer.sql.runtime.Converters.tryConvert(1, platformClassOf(Boolean::class)))
        assertEquals(2L, org.babyfish.jimmer.sql.runtime.Converters.tryConvert(2, platformClassOf(Long::class)))
        assertEquals(3.5.toFloat(), org.babyfish.jimmer.sql.runtime.Converters.tryConvert(3.5, platformClassOf(Float::class)))
        assertEquals('x', org.babyfish.jimmer.sql.runtime.Converters.tryConvert("xyz", platformClassOf(Char::class)))
        assertEquals("A", org.babyfish.jimmer.sql.runtime.Converters.tryConvert(SampleEnum.A, platformClassOf(String::class)))
        assertNull(org.babyfish.jimmer.sql.runtime.Converters.tryConvert("x", platformClassOf(Int::class)))

        assertEquals("OPTIMISTIC_LOCK_ERROR", SaveErrorCode.ILLEGAL_VERSION.name)
        assertEquals(SaveErrorCode.OPTIMISTIC_LOCK_ERROR, SaveErrorCode.ILLEGAL_VERSION)
        assertTrue(SaveErrorCode.NOT_UNIQUE in SaveErrorCode.values())
        assertEquals(CacheAbandonedCallbackForLog.INSTANCE, CacheAbandonedCallbackForLog.INSTANCE)
        CacheAbandonedCallbackForLog.INSTANCE.abandoned(sourceEntityType().nameProp, CacheAbandonedCallback.Reason.FIELD_FILTER_USED)
    }

    private enum class SampleEnum { A }

    @Test
    fun testEvictContext() {
        val source = sourceEntityType()
        assertNull(EvictContext.get())
        var first: EvictContext? = null
        var nestedSame = false
        EvictContext.execute {
            first = EvictContext.get()
            assertNotNull(first)
            assertTrue(first!!.add(source.type, "1"))
            assertFalse(first!!.add(source.type, "1"))
            assertTrue(first!!.add(source.nameProp, "2"))
            assertFalse(first!!.add(source.nameProp, "2"))
            first!!.disable(source.nameProp)
            assertFalse(first!!.isAllowed(source.nameProp))
            EvictContext.execute {
                nestedSame = EvictContext.get() === first
            }
        }
        assertTrue(nestedSame)
        assertNull(EvictContext.get())
    }

    @Test
    fun testTriggersImplListenersAndEvents() {
        val source = sourceEntityType()
        val target = NativeFakeType("Target", String::class)
        val targetId = NativeFakeProp(target, "id", PropId.byIndex(0), ImmutablePropCategory.SCALAR)
        target.addProp(targetId, true)
        val association = NativeFakeProp(
            source.type,
            "target",
            PropId.byIndex(2),
            ImmutablePropCategory.REFERENCE,
            String::class,
            target
        )
        source.type.addProp(association)

        val triggers = TriggersImpl(false)
        assertFalse(triggers.isTransaction)
        val associationEvents = mutableListOf<AssociationEvent>()
        val listener = AssociationListener { associationEvents += it }
        triggers.addAssociationListener(association, listener)
        triggers.fireMiddleTableInsert(association, "1", "2", null, "r")
        assertEquals(1, associationEvents.size)
        assertEquals(AssociationEvent.Type.ATTACH, associationEvents[0].type)
        assertEquals("1", associationEvents[0].sourceId)
        assertEquals("2", associationEvents[0].attachedTargetId)
        triggers.fireMiddleTableDelete(association, "1", "2", null, "r")
        assertEquals(2, associationEvents.size)
        assertEquals(AssociationEvent.Type.DETACH, associationEvents[1].type)
        assertEquals("2", associationEvents[1].detachedTargetId)
        triggers.fireAssociationEvict(association, "1", null, "r")
        assertEquals(3, associationEvents.size)
        assertTrue(associationEvents[2].isEvict)
        triggers.removeAssociationListener(association, listener)
        triggers.fireAssociationEvict(association, "1", null, "r")
        assertEquals(3, associationEvents.size)

        val entityEvents = mutableListOf<EntityEvent<*>>()
        val entityListener = EntityListener<ImmutableSpi> { entityEvents += it }
        triggers.addEntityListener(source.type, entityListener)
        triggers.fireEntityEvict(source.type, "1", null, "e")
        assertEquals(1, entityEvents.size)
        assertTrue(entityEvents[0].isEvict)
        triggers.removeEntityListener(source.type, entityListener)
        triggers.fireEntityEvict(source.type, "1", null, "e")
        assertEquals(1, entityEvents.size)

        triggers.initialize(object : SqlClientImplementor {})
        assertFailsWith<IllegalStateException> {
            triggers.initialize(object : SqlClientImplementor {})
        }
        assertFailsWith<IllegalArgumentException> {
            TriggersImpl(false).initialize(null)
        }
    }

    @Test
    fun testArrayUtils() {
        assertTrue(ArrayUtils.toObject(intArrayOf(1, 2, 3))!!.contentEquals(arrayOf(1, 2, 3)))
        assertTrue(ArrayUtils.toObject(longArrayOf(4L))!!.contentEquals(arrayOf(4L)))
        assertEquals(0, ArrayUtils.toObject(intArrayOf())!!.size)
        assertNull(ArrayUtils.toObject(null as IntArray?))
        assertTrue(ArrayUtils.toObject(arrayOf("a", "b"))!!.contentEquals(arrayOf("a", "b")))
        assertTrue(ArrayUtils.toObject(booleanArrayOf(true, false))!!.contentEquals(arrayOf(true, false)))
        assertTrue(ArrayUtils.toObject(charArrayOf('a'))!!.contentEquals(arrayOf('a')))
        assertTrue(ArrayUtils.toObject(byteArrayOf(1))!!.contentEquals(arrayOf<Byte>(1)))
        assertTrue(ArrayUtils.toObject(shortArrayOf(2))!!.contentEquals(arrayOf<Short>(2)))
        assertTrue(ArrayUtils.toObject(floatArrayOf(1.5f))!!.contentEquals(arrayOf(1.5f)))
        assertTrue(ArrayUtils.toObject(doubleArrayOf(2.5))!!.contentEquals(arrayOf(2.5)))
        assertFailsWith<IllegalArgumentException> { ArrayUtils.toObject("not-array") }
        assertFailsWith<IllegalArgumentException> { ArrayUtils.toObject(null as Any?) }
    }

    @Test
    fun testMutationKeysWithoutLogicalDeleted() {
        val source = sourceEntityType()
        assertNull(MutationKeys.activeStateKeyProp(source.type))
        assertEquals(listOf(source.nameProp), MutationKeys.matchingKeyProps(source.type, listOf(source.nameProp)).toList())
        assertTrue(MutationKeys.keyAndLogicalDeletedProps(source.type, emptyList()).isEmpty())
        assertNull(MutationKeys.logicalDeletedConflictPredicate(source.type))
    }

    @Test
    fun testSimpleFetcherCommonCore() {
        val source = sourceEntityType()
        val fetcher = Fetchers.of<Any>(source.type)
        assertTrue(fetcher.fieldMap.isEmpty())
        val scalar = fetcher.allScalarFields()
        assertTrue(scalar.fieldMap.containsKey("id"))
        assertTrue(scalar.fieldMap.containsKey("name"))
        val added = scalar.remove("name").add("id")
        assertEquals(setOf("id"), added.fieldMap.keys)
        assertEquals(setOf("id", "name"), scalar.allTableFields().fieldMap.keys)
        assertTrue(scalar.toString(false).contains("Source"))
    }

    @Test
    fun testFetcherConfigurationAndChildFields() {
        val source = sourceEntityType()
        val target = NativeFakeType("Target", String::class)
        val targetId = NativeFakeProp(target, "id", PropId.byIndex(0), ImmutablePropCategory.SCALAR)
        target.addProp(targetId, true)
        val association = NativeFakeProp(
            source.type,
            "target",
            PropId.byIndex(2),
            ImmutablePropCategory.REFERENCE,
            String::class,
            target
        )
        source.type.addProp(association)

        val base = Fetchers.of<Any>(source.type)
        assertEquals(setOf("target"), base.allReferenceFields().fieldMap.keys)
        assertEquals(setOf("id", "name", "target"), base.allTableFields().fieldMap.keys)
        assertSame(base, base.remove("missing"))
        assertSame(base, base.remove(null))
        assertFailsWith<IllegalArgumentException> { base.add(null) }

        val configured = base.add("target", null) { config ->
            config.batch(5)
            (config as org.babyfish.jimmer.sql.fetcher.ListFieldConfig<*, *>).limit(10, 2)
            (config as org.babyfish.jimmer.sql.fetcher.ReferenceFieldConfig<*, *>)
                .fetchType(org.babyfish.jimmer.sql.fetcher.ReferenceFetchType.SELECT)
        }
        val field = configured.fieldMap["target"]!!
        assertTrue(configured.toString(true).contains("\n"))
        assertEquals(5, field.batchSize)
        assertEquals(10, field.limit)
        assertEquals(2, field.offset)
        assertEquals(org.babyfish.jimmer.sql.fetcher.ReferenceFetchType.SELECT, field.fetchType)
        assertEquals(false, field.isRawId)
        assertNull(field.childFetcher)

        val child = Fetchers.of<Any>(target).add("id")
        val withChild = base.add("target", child)
        assertSame(child, withChild.fieldMap["target"]!!.childFetcher)
        assertSame(child, withChild.fieldMap["target"]!!.getChildFetcher(true))

        val raw = base.add("target", org.babyfish.jimmer.sql.fetcher.IdOnlyFetchType.RAW)
        assertEquals(true, raw.fieldMap["target"]!!.isRawId)

        val recursive = base.addRecursion("target") { config ->
            (config as org.babyfish.jimmer.sql.fetcher.RecursiveFieldConfig<*, *>).depth(3)
        }
        val recursiveField = recursive.fieldMap["target"]!!
        assertSame(base, recursiveField.childFetcher)
        assertNotNull(recursiveField.recursionStrategy)
        assertEquals(3, (recursiveField.recursionStrategy as org.babyfish.jimmer.sql.fetcher.impl.DefaultRecursionStrategy<*>).getDepth())
        assertFailsWith<IllegalArgumentException> {
            base.add("target", null) { config -> config.batch(-1) }
        }
        assertFailsWith<IllegalArgumentException> {
            base.add("target", null) { config ->
                (config as org.babyfish.jimmer.sql.fetcher.ListFieldConfig<*, *>).limit(1, -1)
            }
        }
    }

    @Test
    fun testEmbeddableObjectsCompletion() {
        val source = sourceEntityType()
        val complete = NativeFakeEntity(source.type, mapOf(source.idProp.id to 1L))
        val incomplete = NativeFakeEntity(source.type, emptyMap())
        assertTrue(EmbeddableObjects.isCompleted(complete))
        assertFalse(EmbeddableObjects.isCompleted(incomplete))
        assertFailsWith<IllegalArgumentException> { EmbeddableObjects.isCompleted("not-spi") }
    }

    @Test
    fun testFetcherIds() {
        val source = sourceEntityType()
        val entity = NativeFakeEntity(source.type, mapOf(source.idProp.id to 42L))
        assertEquals(42L, Ids.idOf(entity))
        assertNull(Ids.idOf(null))
    }

    @Test
    fun testMiddleRowMerge() {
        val old = MiddleRow<String, String>("s", null, true, null)
        val new = MiddleRow<String, String>(null, "t", null, "v")
        val merged = MiddleRow.merge(old, new)!!
        assertEquals("s", merged.sourceId)
        assertEquals("t", merged.targetId)
        assertEquals(true, merged.deleted)
        assertEquals("v", merged.filteredValue)
        assertEquals(new, MiddleRow.merge(null, new))
        assertNull(MiddleRow.merge(old, null))
    }

    @Test
    fun testColumnAccessors() {
        val tuple = org.babyfish.jimmer.sql.ast.tuple.Tuple2<Any?, Any?>(1L, "a")
        assertEquals(1L, ColumnAccessors.get(tuple, 0, null))
        assertEquals("a", ColumnAccessors.get(tuple, 1, null))
        assertNull(ColumnAccessors.get(null, 0, null))
        val array = arrayOf<Any?>(1L, "a")
        val updated = ColumnAccessors.set(
            array,
            mapOf(1 to "b"),
            org.babyfish.jimmer.sql.runtime.TupleCreator { it }
        ) as Array<*>
        assertEquals("b", updated[1])
    }

    @Test
    fun testFetcherWriter() {
        val source = sourceEntityType()
        val fetcher = Fetchers.of<Any>(source.type).allScalarFields()
        val writer = FetcherWriter()
        writer.writeRoot(fetcher)
        val text = writer.toString()
        assertTrue(text.contains("Source"))
        assertTrue(text.contains("name"))
        assertTrue(text.contains("{"))
    }

    @Test
    fun testFetchingCache() {
        val source = sourceEntityType()
        val field = Fetchers.of<Any>(source.type).allScalarFields().fieldMap["id"]!!
        val cache = FetchingCache()
        assertNull(cache.get(field, "k"))
        cache.put(field, "k", "v")
        assertEquals("v", cache.get(field, "k"))
        cache.put(field, "n", null)
        assertNull(cache.get(field, "n"))
        assertEquals(null, FetchingCache.unwrap(null))
        assertEquals("x", FetchingCache.unwrap("x"))
    }

    @Test
    fun testLegacyNativeExpressions() {
        val p = org.babyfish.jimmer.sql.ast.Expression.value(10L).gt(5L)
            .and(org.babyfish.jimmer.sql.ast.Expression.value(10L).isNotNull())
        val ctx = org.babyfish.jimmer.sql.db.SqlRenderContext()
        p.renderTo(ctx)
        assertEquals("((? > ?) and ? is not null)", ctx.buildCommand().sql)
        assertEquals(listOf(10L, 5L, 10L), ctx.buildCommand().parameters.map { it.value })

        val p2 = org.babyfish.jimmer.sql.ast.Expression.value("abc").like("a%").not()
        val c2 = org.babyfish.jimmer.sql.db.SqlRenderContext()
        p2.renderTo(c2)
        assertEquals("not (? like ?)", c2.buildCommand().sql)
        assertEquals(listOf("abc", "a%"), c2.buildCommand().parameters.map { it.value })

        val p3 = org.babyfish.jimmer.sql.ast.Predicate.and(
            org.babyfish.jimmer.sql.ast.Predicate.sql("1 = 0"),
            org.babyfish.jimmer.sql.ast.Expression.value(1L).eq(2L)
        )
        val c3 = org.babyfish.jimmer.sql.db.SqlRenderContext()
        p3!!.renderTo(c3)
        assertEquals("(1 = 0 and (? = ?))", c3.buildCommand().sql)
        assertEquals(listOf(1L, 2L), c3.buildCommand().parameters.map { it.value })
    }

    @Test
    fun testSimpleFiltersMetadata() {
        val source = sourceEntityType()
        val filter = object : Filter<Props> {
            override fun filter(args: FilterArgs<Props>?) {}
        }
        val filters = SimpleFilters()
            .registerTarget(source.nameProp, filter)
            .registerBehavior(source.type, LogicalDeletedBehavior.IGNORED)
            .registerTargetParameterMapRef(
                source.nameProp,
                org.babyfish.jimmer.lang.Ref.of(org.babyfish.jimmer.sql.compat.emptyPlatformSortedMap<String, Any>())
            )
        assertSame(filter, filters.getTargetFilter(source.nameProp))
        assertSame(filter, filters.getTargetFilter(source.nameProp, false))
        assertNull(filters.getTargetFilter(source.nameProp, true))
        assertTrue(filters.getBehavior(source.nameProp) == LogicalDeletedBehavior.IGNORED)
        assertNotNull(filters.getTargetParameterMapRef(source.nameProp))
    }

}
