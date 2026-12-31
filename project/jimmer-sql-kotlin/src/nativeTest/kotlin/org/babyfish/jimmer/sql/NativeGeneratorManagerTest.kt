package org.babyfish.jimmer.sql

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertNull
import kotlin.test.assertSame
import org.babyfish.jimmer.meta.ImmutableProp
import org.babyfish.jimmer.meta.ImmutableType
import org.babyfish.jimmer.compat.PlatformClass
import org.babyfish.jimmer.compat.platformClassOf
import org.babyfish.jimmer.sql.di.LogicalDeletedValueGeneratorProvider
import org.babyfish.jimmer.sql.di.UserIdGeneratorProvider
import org.babyfish.jimmer.sql.meta.IdGenerator
import org.babyfish.jimmer.sql.meta.LogicalDeletedValueGenerator
import org.babyfish.jimmer.sql.meta.MetadataStrategy
import org.babyfish.jimmer.sql.meta.UserIdGenerator

private class GenType : ImmutableType {
    override val version = "1"
    override val kotlinClass = GenModel::class
    override val superTypes: Set<ImmutableType> get() = emptySet()
    override val draftFactory: ((org.babyfish.jimmer.runtime.DraftContext?, Any?) -> org.babyfish.jimmer.runtime.DraftSpi)? = null
    override val props: Map<String, ImmutableProp> get() = emptyMap()
    override val idProp: ImmutableProp get() = error("unused")
    override val versionProp: ImmutableProp? = null
    override val declaredProps: Map<String, ImmutableProp> get() = emptyMap()
    override val allTypes: Set<ImmutableType> get() = setOf(this)
    override val directDerivedTypes: Set<ImmutableType> get() = emptySet()
    override val allDerivedTypes: Set<ImmutableType> get() = emptySet()
    override val isEntity = true
    override val isInstantiable = true
    override val isMappedSuperclass = false
    override val isEmbeddable = false
    override val immutableAnnotation: Annotation? = null
}
private class GenModel

private object TestIdGenerator : IdGenerator
private object TestUserGenerator : UserIdGenerator<String> {
    override fun generate(entityType: PlatformClass<*>?): String = "generated"
}
private object TestLogicalGenerator : LogicalDeletedValueGenerator<String> {
    override fun generate(): String = "deleted"
}

class NativeGeneratorManagerTest {

    @Test
    fun testGeneratorLookupAndProviders() {
        @Suppress("UNCHECKED_CAST")
        val typeClass = platformClassOf(GenModel::class) as PlatformClass<GenModel>
        val userIdProvider = object : UserIdGeneratorProvider {
            override fun get(ref: String, sqlClient: SqlClient): UserIdGenerator<*> {
                assertEquals("ref", ref)
                return TestUserGenerator
            }
            override fun get(type: PlatformClass<UserIdGenerator<*>>, sqlClient: SqlClient): UserIdGenerator<*> =
                TestUserGenerator
        }
        val logicalProvider = object : LogicalDeletedValueGeneratorProvider {
            override fun get(ref: String, sqlClient: SqlClient): LogicalDeletedValueGenerator<*> {
                assertEquals("logical", ref)
                return TestLogicalGenerator
            }
            override fun get(type: PlatformClass<LogicalDeletedValueGenerator<*>>, sqlClient: SqlClient): LogicalDeletedValueGenerator<*> =
                TestLogicalGenerator
        }
        val manager = GeneratorManager(
            mapOf(platformClassOf(GenModel::class) to TestIdGenerator),
            userIdProvider,
            logicalProvider,
            MetadataStrategy(null, null, null, null, null, null)
        )
        val type = GenType()
        assertSame(TestIdGenerator, manager.getIdGenerator(type))
        assertNull(manager.getLogicalDeletedValueGenerator(null))
        val client = SqlClient.newBuilder().build()
        manager.initialize(client)
        assertSame(TestUserGenerator, manager.getUserIdGenerator("ref"))
        assertSame(TestUserGenerator, manager.getUserIdGenerator(typeClass))
        assertSame(TestLogicalGenerator, manager.getLogicalDeletedValueGenerator("logical"))
        assertSame(TestLogicalGenerator, manager.getLogicalDeletedValueGenerator(typeClass))
        assertFailsWith<IllegalStateException> {
            GeneratorManager(emptyMap(), null, null, manager.metadataStrategy).getUserIdGenerator("ref")
        }
    }
}
