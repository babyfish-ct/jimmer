package org.babyfish.jimmer.sql.meta.impl

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertSame
import org.babyfish.jimmer.compat.PlatformFunction
import org.babyfish.jimmer.compat.PlatformClass
import org.babyfish.jimmer.meta.ImmutableProp
import org.babyfish.jimmer.meta.ImmutableType
import org.babyfish.jimmer.sql.meta.DatabaseNamingStrategy
import org.babyfish.jimmer.sql.meta.ForeignKeyStrategy
import org.babyfish.jimmer.sql.meta.MetadataStrategy
import org.babyfish.jimmer.sql.meta.ScalarTypeStrategy
import org.babyfish.jimmer.sql.meta.SqlTypeStrategy

class NativeMetaCacheTest {

    private fun strategy(): MetadataStrategy {
        val namingStrategy = object : DatabaseNamingStrategy {
            override fun tableName(type: ImmutableType): String = "t"
            override fun sequenceName(type: ImmutableType): String = "s"
            override fun columnName(prop: ImmutableProp): String = "c"
            override fun foreignKeyColumnName(prop: ImmutableProp): String = "fk"
            override fun middleTableName(prop: ImmutableProp): String = "m"
            override fun middleTableBackRefColumnName(prop: ImmutableProp): String = "mb"
            override fun middleTableTargetRefColumnName(prop: ImmutableProp): String = "mt"
        }
        val sqlTypeStrategy = object : SqlTypeStrategy {
            override fun sqlType(elementType: PlatformClass<*>): String? = null
            override fun arrayTypeSuffix(): String = ""
        }
        val scalarTypeStrategy = object : ScalarTypeStrategy {
            override fun getOverriddenSqlType(prop: ImmutableProp): PlatformClass<*>? = null
        }
        return MetadataStrategy(
            null,
            namingStrategy,
            ForeignKeyStrategy.REAL,
            sqlTypeStrategy,
            scalarTypeStrategy,
            null
        )
    }

    @Test
    fun testCacheValuesPerStrategy() {
        var calls = 0
        val cache = MetaCache(PlatformFunction { strategy ->
            calls++
            "value-$calls"
        })
        val s1 = strategy()
        val s2 = strategy()
        assertEquals(0, calls)
        assertEquals("value-1", cache.get(s1))
        assertEquals("value-1", cache.get(s1))
        assertEquals(1, calls)
        assertEquals("value-2", cache.get(s2))
        assertEquals(2, calls)
        assertSame(cache.get(s1), cache.get(s1))
    }

    @Test
    fun testMaxCountAndNullCreator() {
        val limited = MetaCache(PlatformFunction { "v" }, 1)
        limited.get(strategy())
        assertFailsWith<IllegalStateException> { limited.get(strategy()) }

    }
}
