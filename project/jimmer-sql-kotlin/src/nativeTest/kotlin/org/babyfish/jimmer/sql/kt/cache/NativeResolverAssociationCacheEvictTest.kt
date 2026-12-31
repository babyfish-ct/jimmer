package org.babyfish.jimmer.sql.kt.cache

import org.babyfish.jimmer.meta.ImmutableProp
import org.babyfish.jimmer.meta.immutablePropOfKProperty
import org.babyfish.jimmer.sql.cache.Cache
import org.babyfish.jimmer.sql.kt.ast.expression.eq
import org.babyfish.jimmer.sql.kt.common.AbstractTest
import org.babyfish.jimmer.sql.kt.common.createCache
import org.babyfish.jimmer.sql.kt.model.classic.store.BookStore
import org.babyfish.jimmer.sql.kt.model.classic.store.fetchBy
import org.babyfish.jimmer.sql.kt.model.classic.store.id
import kotlin.test.Test
import kotlin.test.assertEquals

class NativeResolverAssociationCacheEvictTest : AbstractTest() {

    @Test
    fun testResolverCacheEvictedByAssociationEvict() {
        val client = sqlClient {
            setCacheFactory(
                object : KCacheFactory {
                    override fun createResolverCache(prop: ImmutableProp): Cache<*, *>? =
                        if (prop.name == "bookCount") {
                            createCache<Any, Any>(prop)
                        } else {
                            null
                        }
                }
            )
        }
        resetDatabase()
        fun query(): Int =
            client.createQuery(BookStore::class) {
                where(table.id eq 1L)
                select(
                    table.fetchBy {
                        bookCount()
                    }
                )
            }.execute(null).single().bookCount

        assertEquals(9, query())
        assertEquals(2, executions.size)

        assertEquals(9, query())
        assertEquals(3, executions.size)

        client.triggers.fireAssociationEvict(
            immutablePropOfKProperty(BookStore::books),
            1L
        )
        assertEquals(9, query())
        assertEquals(5, executions.size)
    }
}
