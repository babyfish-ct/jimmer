package org.babyfish.jimmer.sql.kt.query

import org.babyfish.jimmer.meta.ImmutableType
import org.babyfish.jimmer.sql.cache.Cache
import org.babyfish.jimmer.sql.kt.cache.KCacheFactory
import org.babyfish.jimmer.sql.kt.common.AbstractTest
import org.babyfish.jimmer.sql.kt.common.createCache
import org.babyfish.jimmer.sql.kt.model.classic.store.BookStore
import kotlin.test.Test
import kotlin.test.assertEquals

class ObjectCacheEntityTest : AbstractTest() {

    private val cachedClient = sqlClient {
        setCacheFactory(
            object : KCacheFactory {
                override fun createObjectCache(type: ImmutableType): Cache<*, *>? =
                    if (type.kotlinClass == BookStore::class) {
                        createCache<Any, Any>(type)
                    } else {
                        null
                    }
            }
        )
    }

    @Test
    fun testFindByIdsAndFindMapByIdsUseObjectCache() {
        resetDatabase()
        val ids = listOf(1L, 2L)
        val list = cachedClient.entities.findByIds(BookStore::class, ids)
        assertEquals(listOf(1L, 2L), list.map { it.id })
        assertEquals(1, executions.size)

        val map = cachedClient.entities.findMapByIds(BookStore::class, ids)
        assertEquals(setOf(1L, 2L), map.keys)
        assertEquals("O'REILLY", map[1L]?.name)
        assertEquals("MANNING", map[2L]?.name)
        assertEquals(1, executions.size)

        val single = cachedClient.entities.findById(BookStore::class, 1L)
        assertEquals("O'REILLY", single?.name)
        assertEquals(1, executions.size)
    }
}
