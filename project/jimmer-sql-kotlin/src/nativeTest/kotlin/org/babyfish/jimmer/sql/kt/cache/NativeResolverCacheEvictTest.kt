package org.babyfish.jimmer.sql.kt.cache

import org.babyfish.jimmer.kt.new
import org.babyfish.jimmer.meta.ImmutableProp
import org.babyfish.jimmer.sql.ast.mutation.SaveMode
import org.babyfish.jimmer.sql.cache.Cache
import org.babyfish.jimmer.sql.kt.ast.expression.eq
import org.babyfish.jimmer.sql.kt.common.AbstractMutationTest
import org.babyfish.jimmer.sql.kt.common.createCache
import org.babyfish.jimmer.sql.kt.model.classic.store.BookStore
import org.babyfish.jimmer.sql.kt.model.classic.store.fetchBy
import org.babyfish.jimmer.sql.kt.model.classic.store.id
import org.babyfish.jimmer.sql.kt.model.classic.store.by
import org.babyfish.jimmer.sql.kt.model.classic.store.name
import org.babyfish.jimmer.sql.kt.model.classic.store.version
import kotlin.test.Test

class NativeResolverCacheEvictTest : AbstractMutationTest() {

    @Test
    fun testResolverCacheEvictedByEntityUpdate() {
        val client = sqlClient {
            setCacheFactory(
                object : KCacheFactory {
                    override fun createResolverCache(prop: ImmutableProp): Cache<*, *> =
                        createCache<Any, Any>(prop)
                }
            )
        }
        connectAndExpect({
            fun query(): String =
                client.createQuery(BookStore::class) {
                    where(table.id eq 1L)
                    select(
                        table.fetchBy {
                            nameWithVersion()
                        }
                    )
                }.execute(it).single().nameWithVersion

            val first = query()
            client.entities.forConnection(it).save(
                new(BookStore::class).by {
                    id = 1L
                    name = "O'REILLY-2"
                    version = 0
                }
            ) {
                setMode(SaveMode.UPDATE_ONLY)
            }
            val second = query()
            "$first:$second"
        }) {
            statement {}
            statement {}
            statement {
                sql("update BOOK_STORE set NAME = ?, VERSION = ? where ID = ? and VERSION = ?")
            }
            statement {}
            statement {}
            value("O'REILLY#0:O'REILLY-2#1")
        }
    }
}
