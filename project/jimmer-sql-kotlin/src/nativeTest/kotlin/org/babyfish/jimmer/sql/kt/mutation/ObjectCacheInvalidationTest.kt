package org.babyfish.jimmer.sql.kt.mutation

import org.babyfish.jimmer.kt.new
import org.babyfish.jimmer.meta.ImmutableType
import org.babyfish.jimmer.sql.ast.mutation.SaveMode
import org.babyfish.jimmer.sql.cache.Cache
import org.babyfish.jimmer.sql.kt.ast.expression.eq
import org.babyfish.jimmer.sql.kt.cache.KCacheFactory
import org.babyfish.jimmer.sql.kt.common.AbstractMutationTest
import org.babyfish.jimmer.sql.kt.common.createCache
import org.babyfish.jimmer.sql.kt.model.inheritance.Role
import org.babyfish.jimmer.sql.kt.model.inheritance.by
import org.babyfish.jimmer.sql.kt.model.inheritance.id
import org.babyfish.jimmer.sql.kt.model.inheritance.name
import kotlin.test.Test

class ObjectCacheInvalidationTest : AbstractMutationTest() {

    private fun cachedClient() = sqlClient {
        setCacheFactory(object : KCacheFactory {
            override fun createObjectCache(type: ImmutableType): Cache<*, *>? =
                if (type.kotlinClass == Role::class) createCache<Any, Any>(type) else null
        })
    }

    @Test
    fun testSaveInvalidatesObjectCache() {
        val client = cachedClient()
        connectAndExpect({
            val first = client.entities.forConnection(it).findById(Role::class, 100L)
            client.entities.forConnection(it).save(
                new(Role::class).by {
                    id = 100L
                    name = "r_1_updated"
                }
            ) {
                setMode(SaveMode.UPDATE_ONLY)
            }
            val second = client.entities.forConnection(it).findById(Role::class, 100L)
            "${first?.name}:${second?.name}"
        }) {
            repeat(3) { statement {} }
            value("r_1:r_1_updated")
        }
    }

    @Test
    fun testDeleteInvalidatesObjectCache() {
        val client = cachedClient()
        connectAndExpect({
            val first = client.entities.forConnection(it).findById(Role::class, 100L)
            val deleted = client.createDelete(Role::class) {
                where(table.id eq 100L)
            }.execute(it)
            val second = client.entities.forConnection(it).findById(Role::class, 100L)
            "${first?.name}:$deleted:${second?.name}"
        }) {
            repeat(3) { statement {} }
            value("r_1:1:null")
        }
    }
}
