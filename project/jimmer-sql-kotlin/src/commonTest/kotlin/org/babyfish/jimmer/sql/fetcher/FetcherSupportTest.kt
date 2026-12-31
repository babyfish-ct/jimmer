package org.babyfish.jimmer.sql.fetcher

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertSame
import kotlin.test.assertTrue
import org.babyfish.jimmer.sql.ast.table.BaseTable
import org.babyfish.jimmer.sql.ast.table.spi.BaseTableFactoryImpl
import org.babyfish.jimmer.sql.ast.table.spi.TableLike
import org.babyfish.jimmer.sql.ast.table.spi.WeakJoinMetadata
import org.babyfish.jimmer.sql.compat.platformClassOf
import org.babyfish.jimmer.sql.fetcher.impl.DefaultRecursionStrategy

private class FakeTableLike(val name: String) : TableLike<Any>
private class FakeBaseTable(val name: String) : BaseTable

class FetcherSupportTest {

    @Test
    fun testDefaultRecursionStrategy() {
        val zero = DefaultRecursionStrategy.of<Any>(-5)
        assertEquals(0, zero.getDepth())
        assertFalse(zero.isRecursive(RecursionStrategy.Args("e", 0)))

        val three = DefaultRecursionStrategy.of<Any>(3)
        assertEquals(3, three.getDepth())
        assertTrue(three.isRecursive(RecursionStrategy.Args("e", 0)))
        assertTrue(three.isRecursive(RecursionStrategy.Args("e", 2)))
        assertFalse(three.isRecursive(RecursionStrategy.Args("e", 3)))
        assertSame(DefaultRecursionStrategy.of<Any>(3), DefaultRecursionStrategy.of<Any>(3))

        val unlimited = DefaultRecursionStrategy.of<Any>(Int.MAX_VALUE)
        assertEquals(Int.MAX_VALUE, unlimited.getDepth())
        assertTrue(unlimited.isRecursive(RecursionStrategy.Args("e", 100000)))

        val large = DefaultRecursionStrategy.of<Any>(12)
        assertEquals(12, large.getDepth())
        assertTrue(large.isRecursive(RecursionStrategy.Args("e", 11)))
        assertFalse(large.isRecursive(RecursionStrategy.Args("e", 12)))
    }

    @Test
    fun testBaseTableFactoryDelegatesCreators() {
        val nonNull = FakeTableLike("non-null")
        val nullable = FakeTableLike("nullable")
        var receivedNonNull: BaseTable? = null
        var receivedNullable: BaseTable? = null
        val factory = BaseTableFactoryImpl<FakeTableLike, FakeTableLike>(
            { base -> receivedNonNull = base; nonNull },
            { base -> receivedNullable = base; nullable }
        )
        val base1 = FakeBaseTable("b1")
        val base2 = FakeBaseTable("b2")
        assertSame(nonNull, factory.createNonNull(base1))
        assertSame(nullable, factory.createNullable(base2))
        assertSame(base1, receivedNonNull)
        assertSame(base2, receivedNullable)
    }

    @Test
    fun testWeakJoinMetadataProperties() {
        val sourceType = platformClassOf(String::class)
        val targetType = platformClassOf(Int::class)
        val metadata = WeakJoinMetadata(false, true, sourceType, targetType)
        assertEquals(false, metadata.isSourceBaseTable)
        assertEquals(true, metadata.isTargetBaseTable)
        assertSame(sourceType, metadata.sourceEntityType)
        assertSame(targetType, metadata.targetEntityType)
        assertTrue(metadata.toString().contains("sourceBaseTable=false"))
        assertTrue(metadata.toString().contains("targetBaseTable=true"))

        val classOnly = WeakJoinMetadata(true, false, null, null)
        assertEquals(true, classOnly.isSourceBaseTable)
        assertEquals(null, classOnly.targetEntityType)
    }
}
