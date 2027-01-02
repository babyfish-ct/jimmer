package org.babyfish.jimmer.sql.kt.query

import org.babyfish.jimmer.kt.new
import org.babyfish.jimmer.sql.kt.ast.expression.nullableValueIn
import org.babyfish.jimmer.sql.kt.ast.expression.nullableValueNotIn
import org.babyfish.jimmer.sql.kt.ast.expression.valueIn
import org.babyfish.jimmer.sql.kt.common.AbstractQueryTest
import org.babyfish.jimmer.sql.kt.model.embedded.*
import org.babyfish.jimmer.sql.kt.model.embedded.p4bug524.*
import kotlin.test.Test

class InCollectionTest : AbstractQueryTest() {

    @Test
    fun testEmbedded() {
        executeAndExpect(
            sqlClient.createQuery(Machine::class) {
                where(
                    table.location nullableValueIn listOf(
                        new(Location::class).by {
                            host = "localhost"
                            port = 80
                        },
                        new(Location::class).by {
                            host = "localhost"
                            port = 443
                        },
                        new(Location::class).by {
                            host = "127.0.0.1"
                            port = 80
                        },
                        new(Location::class).by {
                            host = "127.0.0.1"
                            port = 443
                        },
                        new(Location::class).by {
                            host = "localhost"
                            port = null
                        },
                        new(Location::class).by {
                            host = "127.0.0.1"
                            port = null
                        }
                    )
                )
                select(
                    table.fetchBy {
                        location()
                    }
                )
            }
        ) {
            sql(
                """select tb_1_.ID, tb_1_.HOST, tb_1_.PORT 
                    |from MACHINE tb_1_ 
                    |where (
                    |--->(tb_1_.HOST, tb_1_.PORT) in ((?, ?), (?, ?), (?, ?), (?, ?)) 
                    |--->or 
                    |--->tb_1_.PORT is null and tb_1_.HOST in (?, ?)
                    |)""".trimMargin()
            ).variables(
                "localhost",
                80,
                "localhost",
                443,
                "127.0.0.1",
                80,
                "127.0.0.1",
                443,
                "localhost",
                "127.0.0.1"
            )
        }
    }

    @Test
    fun testEmbeddedPathOfBug596() {
        executeAndExpect(
            sqlClient.createQuery(Machine::class) {
                where(table.location.host valueIn listOf("localshot", "127.0.0.1"))
                select(table.id)
            }
        ) {
            sql(
                """select tb_1_.ID 
                    |from MACHINE tb_1_ 
                    |where tb_1_.HOST in (?, ?)""".trimMargin()
            )
        }
    }

    @Test
    fun testShallowEmbeddedPathOfBug596() {
        executeAndExpect(
            sqlClient
                .createQuery(Transform::class) {
                    where(
                        table.source.leftTop valueIn listOf(
                            Point {
                                x = 100
                                y = 120
                            },
                            Point {
                                x = 150
                                y = 170
                            }
                        )
                    )
                    select(table.id)
                }
        ) {
            sql(
                """select tb_1_.ID 
                    |from TRANSFORM tb_1_ 
                    |where (tb_1_.`LEFT`, tb_1_.TOP) in ((?, ?), (?, ?))""".trimMargin()
            )
        }
    }

    @Test
    fun testNotIn() {
        executeAndExpect(
            sqlClient.createQuery(Machine::class) {
                where(
                    table.location nullableValueNotIn listOf(
                        new(Location::class).by {
                            host = "localhost"
                            port = 80
                        },
                        new(Location::class).by {
                            host = "localhost"
                            port = 443
                        },
                        new(Location::class).by {
                            host = "127.0.0.1"
                            port = 80
                        },
                        new(Location::class).by {
                            host = "127.0.0.1"
                            port = 443
                        },
                        new(Location::class).by {
                            host = "localhost"
                            port = null
                        },
                        new(Location::class).by {
                            host = "127.0.0.1"
                            port = null
                        }
                    )
                )
                select(
                    table.fetchBy {
                        location()
                    }
                )
            }
        ) {
            sql(
                """select tb_1_.ID, tb_1_.HOST, tb_1_.PORT 
                    |from MACHINE tb_1_ 
                    |where 
                    |--->(tb_1_.HOST, tb_1_.PORT) not in (
                    |--->--->(?, ?), (?, ?), (?, ?), (?, ?)
                    |--->) and (
                    |--->--->tb_1_.PORT is not null or 
                    |--->--->tb_1_.HOST not in (?, ?)
                    |--->)""".trimMargin()
            ).variables(
                "localhost",
                80,
                "localhost",
                443,
                "127.0.0.1",
                80,
                "127.0.0.1",
                443,
                "localhost",
                "127.0.0.1"
            )
        }
    }
}
