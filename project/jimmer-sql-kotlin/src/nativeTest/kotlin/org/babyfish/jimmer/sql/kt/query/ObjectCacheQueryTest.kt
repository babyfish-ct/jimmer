package org.babyfish.jimmer.sql.kt.query

import org.babyfish.jimmer.meta.ImmutableType
import org.babyfish.jimmer.sql.cache.Cache
import org.babyfish.jimmer.sql.kt.KSqlClient
import org.babyfish.jimmer.sql.kt.ast.expression.eq
import org.babyfish.jimmer.sql.kt.cache.KCacheFactory
import org.babyfish.jimmer.sql.kt.common.AbstractQueryTest
import org.babyfish.jimmer.sql.kt.common.createCache
import org.babyfish.jimmer.sql.kt.model.classic.book.Book
import org.babyfish.jimmer.sql.kt.model.classic.book.edition
import org.babyfish.jimmer.sql.kt.model.classic.book.fetchBy
import org.babyfish.jimmer.sql.kt.model.classic.book.id
import kotlin.test.Test

class ObjectCacheQueryTest : AbstractQueryTest() {

    private val cachedClient: KSqlClient by lazy {
        sqlClient {
            setCacheFactory(
                object : KCacheFactory {
                    override fun createObjectCache(type: ImmutableType): Cache<*, *> =
                        createCache<Any, Any>(type)
                }
            )
        }
    }

    @Test
    fun testReferenceLoadedFromObjectCache() {
        for (iteration in 0..2) {
            executeAndExpect(
                cachedClient.createQuery(Book::class) {
                    where(table.edition eq 3)
                    orderBy(table.id)
                    select(
                        table.fetchBy {
                            name()
                            store {
                                name()
                            }
                        }
                    )
                }
            ) {
                sql(
                    """select tb_1_.ID, tb_1_.NAME, tb_1_.STORE_ID 
                        |from BOOK tb_1_ 
                        |where tb_1_.EDITION = ? 
                        |order by tb_1_.ID asc""".trimMargin()
                )
                if (iteration == 0) {
                    statement(1).sql(
                        """select tb_1_.ID, tb_1_.NAME, tb_1_.VERSION, tb_1_.WEBSITE 
                            |from BOOK_STORE tb_1_ 
                            |where tb_1_.ID in (?, ?)""".trimMargin()
                    )
                }
                rows(
                    """[
                        |--->{
                        |--->--->"id":3,
                        |--->--->"name":"Learning GraphQL",
                        |--->--->"store":{
                        |--->--->--->"id":1,
                        |--->--->--->"name":"O'REILLY"
                        |--->--->}
                        |--->},{
                        |--->--->"id":6,
                        |--->--->"name":"Effective TypeScript",
                        |--->--->"store":{
                        |--->--->--->"id":1,
                        |--->--->--->"name":"O'REILLY"
                        |--->--->}
                        |--->},{
                        |--->--->"id":9,
                        |--->--->"name":"Programming TypeScript",
                        |--->--->"store":{
                        |--->--->--->"id":1,
                        |--->--->--->"name":"O'REILLY"
                        |--->--->}
                        |--->},{
                        |--->--->"id":12,
                        |--->--->"name":"GraphQL in Action",
                        |--->--->"store":{
                        |--->--->--->"id":2,
                        |--->--->--->"name":"MANNING"
                        |--->--->}
                        |--->}
                        |]""".trimMargin()
                )
            }
        }
    }
}
