package org.babyfish.jimmer.sql.kt.query

import org.babyfish.jimmer.kt.new
import org.babyfish.jimmer.meta.ImmutableType
import org.babyfish.jimmer.sql.ast.mutation.SaveMode
import org.babyfish.jimmer.sql.cache.Cache
import org.babyfish.jimmer.sql.kt.ast.expression.eq
import org.babyfish.jimmer.sql.kt.cache.KCacheFactory
import org.babyfish.jimmer.sql.kt.common.AbstractTest
import org.babyfish.jimmer.sql.kt.common.createCache
import org.babyfish.jimmer.sql.kt.model.classic.book.Book
import org.babyfish.jimmer.sql.kt.model.classic.book.fetchBy
import org.babyfish.jimmer.sql.kt.model.classic.book.id
import org.babyfish.jimmer.sql.kt.model.classic.store.BookStore
import org.babyfish.jimmer.sql.kt.model.classic.store.by
import org.babyfish.jimmer.sql.kt.model.classic.store.id
import org.babyfish.jimmer.sql.kt.model.classic.store.name
import org.babyfish.jimmer.sql.kt.model.classic.store.version
import kotlin.test.Test
import kotlin.test.assertEquals

class ObjectCacheReferenceInvalidationTest : AbstractTest() {

    private val cachedClient = sqlClient {
        setCacheFactory(
            object : KCacheFactory {
                override fun createObjectCache(type: ImmutableType): Cache<*, *>? =
                    createCache<Any, Any>(type)
            }
        )
    }

    @Test
    fun testReferenceObjectCacheInvalidatedByStoreUpdate() {
        resetDatabase()
        fun queryStoreName(): String? =
            cachedClient.createQuery(Book::class) {
                where(table.id eq 3L)
                select(
                    table.fetchBy {
                        store {
                            name()
                        }
                    }
                )
            }.execute(null).single().store?.name

        assertEquals("O'REILLY", queryStoreName())
        assertEquals(2, executions.size)

        cachedClient.entities.save(
            new(BookStore::class).by {
                id = 1L
                name = "O'REILLY-2"
                version = 0
            }
        ) {
            setMode(SaveMode.UPDATE_ONLY)
        }
        assertEquals(3, executions.size)

        assertEquals("O'REILLY-2", queryStoreName())
        assertEquals(5, executions.size)
    }
}
