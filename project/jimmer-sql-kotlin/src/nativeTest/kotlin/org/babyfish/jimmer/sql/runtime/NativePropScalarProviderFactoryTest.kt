package org.babyfish.jimmer.sql.runtime

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertNull
import kotlin.test.assertSame
import org.babyfish.jimmer.meta.ImmutableProp
import org.babyfish.jimmer.meta.ImmutablePropCategory
import org.babyfish.jimmer.meta.ImmutableType
import org.babyfish.jimmer.meta.PropId
import org.babyfish.jimmer.runtime.DraftContext
import org.babyfish.jimmer.runtime.DraftSpi
import org.babyfish.jimmer.sql.compat.PlatformClass
import org.babyfish.jimmer.sql.compat.platformClassOf

private class ProviderType : ImmutableType {
    private val map = linkedMapOf<String, ImmutableProp>()
    private var id: ImmutableProp? = null
    override val version = "1"
    override val kotlinClass = Any::class
    override val superTypes: Set<ImmutableType> get() = emptySet()
    override val draftFactory: ((DraftContext?, Any?) -> DraftSpi)? = null
    override val props: Map<String, ImmutableProp> get() = map
    override val idProp: ImmutableProp get() = id ?: error("no id")
    override val versionProp: ImmutableProp? = null
    override val declaredProps: Map<String, ImmutableProp> get() = map
    override val allTypes: Set<ImmutableType> get() = setOf(this)
    override val directDerivedTypes: Set<ImmutableType> get() = emptySet()
    override val allDerivedTypes: Set<ImmutableType> get() = emptySet()
    override val isEntity = true
    override val isInstantiable = true
    override val isMappedSuperclass = false
    override val isEmbeddable = false
    override val immutableAnnotation: Annotation? = null
    fun add(prop: ImmutableProp, isId: Boolean = false) {
        map[prop.name] = prop
        if (isId) id = prop
    }
}

private class ProviderProp(override val declaringType: ImmutableType) : ImmutableProp {
    override val id = PropId.byIndex(0)
    override val name = "id"
    override val mappedBy: ImmutableProp? = null
    override val isMiddleTableDefinition = false
    override val category = ImmutablePropCategory.SCALAR
    override val targetType: ImmutableType get() = declaringType
}

private class DummyProvider : ScalarProvider<String, String> {
    override val scalarType: PlatformClass<*> = platformClassOf(String::class)
    override val sqlType: PlatformClass<String> get() = throw UnsupportedOperationException()
    override fun toScalar(sqlValue: String): String = sqlValue
    override fun toSql(scalarValue: String): String = scalarValue
}

class NativePropScalarProviderFactoryTest {

    @Test
    fun testCombineFactories() {
        val type = ProviderType()
        val prop = ProviderProp(type)
        type.add(prop, true)
        assertNull(PropScalarProviderFactory.combine(null, null))

        val provider = DummyProvider()
        val first = PropScalarProviderFactory { p -> if (p === prop) provider else null }
        val second = PropScalarProviderFactory { p -> if (p === prop) provider else null }
        assertSame(first, PropScalarProviderFactory.combine(first, null))
        assertSame(first, PropScalarProviderFactory.combine(null, first))
        assertSame(first, PropScalarProviderFactory.combine(first, first))
        val combined = PropScalarProviderFactory.combine(first, second)!!
        assertSame(provider, combined.createScalarProvider(prop))

        val different = PropScalarProviderFactory { p ->
            if (p === prop) object : ScalarProvider<String, String> {
                override val scalarType: PlatformClass<*> = platformClassOf(String::class)
                override val sqlType: PlatformClass<String> get() = throw UnsupportedOperationException()
                override fun toScalar(sqlValue: String): String = sqlValue
                override fun toSql(scalarValue: String): String = scalarValue
            } else null
        }
        assertFailsWith<IllegalStateException> {
            PropScalarProviderFactory.combine(first, different)!!.createScalarProvider(prop)
        }
        val none1 = PropScalarProviderFactory { null }
        val none2 = PropScalarProviderFactory { null }
        val combinedNone = PropScalarProviderFactory.combine(none1, none2)!!
        assertNull(combinedNone.createScalarProvider(prop))
    }
}
