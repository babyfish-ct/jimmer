package org.babyfish.jimmer.sql.kt.microservice

import org.babyfish.jimmer.meta.ImmutableProp
import org.babyfish.jimmer.runtime.ImmutableSpi
import org.babyfish.jimmer.sql.ast.tuple.Tuple2
import org.babyfish.jimmer.sql.db.DbConnectionProvider
import org.babyfish.jimmer.sql.fetcher.Fetcher
import org.babyfish.jimmer.sql.kt.KSqlClient
import org.babyfish.jimmer.sql.kt.common.AbstractQueryTest
import org.babyfish.jimmer.sql.kt.model.microservice.Order
import org.babyfish.jimmer.sql.kt.model.microservice.OrderItem
import org.babyfish.jimmer.sql.kt.model.microservice.fetchBy
import org.babyfish.jimmer.sql.kt.newKSqlClient
import org.babyfish.jimmer.sql.runtime.MicroServiceExchange
import org.babyfish.jimmer.sql.runtime.MicroServiceExporter
import kotlin.test.Test

internal class NativeMicroServiceExchangeImpl(
    private val provider: DbConnectionProvider
) : MicroServiceExchange {

    private val clients = mutableMapOf<String, KSqlClient>()

    private fun client(service: String): KSqlClient = clients.getOrPut(service) {
        newKSqlClient {
            setConnectionProvider(provider)
            setMicroServiceName(service)
            setMicroServiceExchange(this@NativeMicroServiceExchangeImpl)
        }
    }

    override fun findByIds(
        microServiceName: String,
        ids: Collection<*>,
        fetcher: Fetcher<*>
    ): List<ImmutableSpi> =
        MicroServiceExporter(client(microServiceName).javaClient).findByIds(ids, fetcher)

    override fun findByAssociatedIds(
        microServiceName: String,
        prop: ImmutableProp,
        targetIds: Collection<*>,
        fetcher: Fetcher<*>
    ): List<Tuple2<Any?, ImmutableSpi>> =
        MicroServiceExporter(client(microServiceName).javaClient)
            .findByAssociatedIds(prop, targetIds, fetcher)
}

class MicroServiceQueryTest : AbstractQueryTest() {

    @Test
    fun testFetchManyToOne() {
        val client = sqlClient {
            setMicroServiceName("order-item-service")
            setMicroServiceExchange(NativeMicroServiceExchangeImpl(databaseProvider))
        }
        executeAndExpect(
            client.createQuery(OrderItem::class) {
                select(
                    table.fetchBy {
                        allScalarFields()
                        order {
                            allScalarFields()
                        }
                    }
                )
            }
        ) {
            sql(
                """select tb_1_.ID, tb_1_.NAME, tb_1_.ORDER_ID 
                    |from MS_ORDER_ITEM tb_1_""".trimMargin()
            )
            rows(
                """[
                    |{"id":1,"name":"ms-order-1.item-1","order":{"id":1,"name":"ms-order-1"}},
                    |{"id":2,"name":"ms-order-1.item-2","order":{"id":1,"name":"ms-order-1"}},
                    |{"id":3,"name":"ms-order-2.item-1","order":{"id":2,"name":"ms-order-2"}},
                    |{"id":4,"name":"ms-order-2.item-2","order":{"id":2,"name":"ms-order-2"}},
                    |{"id":999,"name":"ms-order-X.item-X","order":null}
                    |]""".trimMargin()
            )
        }
    }

    @Test
    fun testFetchOneToMany() {
        val client = sqlClient {
            setMicroServiceName("order-service")
            setMicroServiceExchange(NativeMicroServiceExchangeImpl(databaseProvider))
        }
        executeAndExpect(
            client.createQuery(Order::class) {
                select(
                    table.fetchBy {
                        allScalarFields()
                        orderItems {
                            allScalarFields()
                        }
                    }
                )
            }
        ) {
            sql(
                """select tb_1_.ID, tb_1_.NAME 
                    |from MS_ORDER tb_1_""".trimMargin()
            )
            rows(
                """[
                    |{"id":1,"name":"ms-order-1","orderItems":[{"id":1,"name":"ms-order-1.item-1"},{"id":2,"name":"ms-order-1.item-2"}]},
                    |{"id":2,"name":"ms-order-2","orderItems":[{"id":3,"name":"ms-order-2.item-1"},{"id":4,"name":"ms-order-2.item-2"}]}
                    |]""".trimMargin()
            )
        }
    }

    @Test
    fun testFetchManyToMany() {
        val client = sqlClient {
            setMicroServiceName("order-item-service")
            setMicroServiceExchange(NativeMicroServiceExchangeImpl(databaseProvider))
        }
        executeAndExpect(
            client.createQuery(OrderItem::class) {
                select(
                    table.fetchBy {
                        allScalarFields()
                        products {
                            allScalarFields()
                        }
                    }
                )
            }
        ) {
            sql(
                """select tb_1_.ID, tb_1_.NAME 
                    |from MS_ORDER_ITEM tb_1_""".trimMargin()
            )
            statement(1).sql(
                """select tb_1_.ORDER_ITEM_ID, tb_1_.PRODUCT_ID 
                    |from MS_ORDER_ITEM_PRODUCT_MAPPING tb_1_ 
                    |where tb_1_.ORDER_ITEM_ID in (?, ?, ?, ?, ?)""".trimMargin()
            )
            rows(
                """[
                    |{"id":1,"name":"ms-order-1.item-1","products":[{"id":1,"name":"ms-product-1"},{"id":2,"name":"ms-product-2"}]},
                    |{"id":2,"name":"ms-order-1.item-2","products":[{"id":2,"name":"ms-product-2"},{"id":3,"name":"ms-product-3"}]},
                    |{"id":3,"name":"ms-order-2.item-1","products":[{"id":1,"name":"ms-product-1"},{"id":3,"name":"ms-product-3"}]},
                    |{"id":4,"name":"ms-order-2.item-2","products":[{"id":1,"name":"ms-product-1"},{"id":2,"name":"ms-product-2"},{"id":3,"name":"ms-product-3"}]},
                    |{"id":999,"name":"ms-order-X.item-X","products":[]}
                    |]""".trimMargin()
            )
        }
    }
}
