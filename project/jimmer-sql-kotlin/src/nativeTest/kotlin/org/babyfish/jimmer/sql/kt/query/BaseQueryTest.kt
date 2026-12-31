package org.babyfish.jimmer.sql.kt.query

import org.babyfish.jimmer.sql.kt.ast.expression.*
import org.babyfish.jimmer.sql.kt.ast.query.baseTableSymbol
import org.babyfish.jimmer.sql.kt.ast.expression.like
import org.babyfish.jimmer.sql.kt.common.AbstractQueryTest
import org.babyfish.jimmer.sql.kt.model.classic.book.Book
import org.babyfish.jimmer.sql.kt.model.classic.book.storeId
import org.babyfish.jimmer.sql.kt.model.classic.store.BookStore
import org.babyfish.jimmer.sql.kt.model.classic.store.fetchBy
import org.babyfish.jimmer.sql.kt.model.classic.store.id
import org.babyfish.jimmer.sql.kt.model.classic.store.name
import kotlin.reflect.KClass
import kotlin.test.Test

class BaseQueryTest : AbstractQueryTest() {

    @Test
    fun testBaseQueryWithFetch() {
        val baseTable = baseTableSymbol {
            sqlClient.createBaseQuery(BookStore::class) {
                selections
                    .add(table)
                    .add(
                        sql(Int::class, "dense_rank() over(order by %e desc)") {
                            expression(
                                subQuery(Book::class) {
                                    where(table.storeId eq parentTable.id)
                                    select(rowCount())
                                }
                            )
                        }
                    )
            }
        }
        executeAndExpect(
            sqlClient.createQuery(baseTable) {
                where(table._2 le 2)
                where(table._1.name like "M")
                select(table._1.fetchBy {
                    allScalarFields()
                    books {
                        allScalarFields()
                    }
                })
            }
        ) {
            sql(
                """select tb_1_.c1, tb_1_.c2, tb_1_.c3, tb_1_.c4 
                    |from (
                    |--->select 
                    |--->--->tb_2_.ID c1, tb_2_.NAME c2, tb_2_.VERSION c3, tb_2_.WEBSITE c4, 
                    |--->--->dense_rank() over(
                    |--->--->--->order by (
                    |--->--->--->--->select count(*) from BOOK tb_3_ 
                    |--->--->--->--->where tb_3_.STORE_ID = tb_2_.ID
                    |--->--->--->) desc
                    |--->--->) c5 
                    |--->from BOOK_STORE tb_2_
                    |) tb_1_ 
                    |where tb_1_.c5 <= ? and tb_1_.c2 like ?""".trimMargin()
            )
            statement(1).sql(
                """select tb_1_.ID, tb_1_.NAME, tb_1_.EDITION, tb_1_.PRICE 
                    |from BOOK tb_1_ where tb_1_.STORE_ID = ?""".trimMargin()
            )
            rows(
                """[{
                    |--->"id":2,
                    |--->"name":"MANNING",
                    |--->"version":0,
                    |--->"website":null,
                    |--->"books":[
                    |--->--->{"id":10,"name":"GraphQL in Action","edition":1,"price":80.0},
                    |--->--->{"id":11,"name":"GraphQL in Action","edition":2,"price":81.0},
                    |--->--->{"id":12,"name":"GraphQL in Action","edition":3,"price":80.0}
                    |--->]
                    |}]""".trimMargin()
            )
        }
    }

    @Test
    fun testNestedBaseQuery() {
        val inner = baseTableSymbol {
            sqlClient.createBaseQuery(BookStore::class) {
                where(table.name like "M%")
                selections.add(table.name)
            }
        }
        val outer = baseTableSymbol {
            sqlClient.createBaseQuery(inner) {
                where(table._1 like "%N%")
                selections.add(table._1)
            }
        }
        executeAndExpect(
            sqlClient.createQuery(outer) {
                where(table._1 like "%ING")
                select(table._1)
            }
        ) {
            sql(
                """select tb_1_.c1 
                    |from (
                    |--->select tb_2_.c1 c1 
                    |--->from (
                    |--->--->select tb_2_.NAME c1 
                    |--->--->from BOOK_STORE tb_2_ 
                    |--->--->where tb_2_.NAME like ?
                    |--->) tb_2_ 
                    |--->where tb_2_.c1 like ?
                    |) tb_1_ 
                    |where tb_1_.c1 like ?""".trimMargin()
            )
            rows("""["MANNING"]""")
        }
    }

    @Test
    fun testUnionAllBaseQuery() {
        val union = baseTableSymbol {
            sqlClient.createBaseQuery(BookStore::class) {
                where(table.name eq "O'REILLY")
                selections.add(table.name)
            } unionAll sqlClient.createBaseQuery(BookStore::class) {
                where(table.name eq "MANNING")
                selections.add(table.name)
            }
        }
        executeAndExpect(
            sqlClient.createQuery(union) {
                where(table._1 like "%I%")
                select(table._1)
            }
        ) {
            sql(
                """select tb_1_.c1 
                    |from (
                    |--->select tb_2_.NAME c1 
                    |--->from BOOK_STORE tb_2_ 
                    |--->where tb_2_.NAME = ? 
                    |--->union all 
                    |--->select tb_2_.NAME c1 
                    |--->from BOOK_STORE tb_2_ 
                    |--->where tb_2_.NAME = ?
                    |) tb_1_ 
                    |where tb_1_.c1 like ?""".trimMargin()
            )
            rows("""["O'REILLY","MANNING"]""")
        }
    }

    @Test
    fun testSelectTableBaseQuery() {
        val baseTable = baseTableSymbol {
            sqlClient.createBaseQuery(BookStore::class) {
                where(table.name like "M%")
                select(table)
            }
        }
        executeAndExpect(
            sqlClient.createQuery(baseTable) {
                where(table.name like "%N%")
                select(table)
            }
        ) {
            sql(
                """select tb_1_.c1, tb_1_.c2, tb_1_.c3, tb_1_.c4 
                    |from (
                    |--->select tb_2_.ID c1, tb_2_.NAME c2, tb_2_.VERSION c3, tb_2_.WEBSITE c4 
                    |--->from BOOK_STORE tb_2_ 
                    |--->where tb_2_.NAME like ?
                    |) tb_1_ 
                    |where tb_1_.c2 like ?""".trimMargin()
            )
            rows(
                """[{"id":2,"name":"MANNING","version":0,"website":null}]"""
            )
        }
    }

    @Test
    fun testNestedBaseQueryWithTableSelection() {
        val inner = baseTableSymbol {
            sqlClient.createBaseQuery(BookStore::class) {
                where(table.name like "M%")
                select(table)
            }
        }
        val outer = baseTableSymbol {
            sqlClient.createBaseQuery(inner) {
                where(table.name like "%N%")
                select(table)
            }
        }
        executeAndExpect(
            sqlClient.createQuery(outer) {
                where(table.name like "%ING")
                select(table.name)
            }
        ) {
            sql(
                """select tb_1_.c2 
                    |from (
                    |--->select tb_2_.c1 c1, tb_2_.c2 c2, tb_2_.c3 c3, tb_2_.c4 c4 
                    |--->from (
                    |--->--->select tb_2_.ID c1, tb_2_.NAME c2, tb_2_.VERSION c3, tb_2_.WEBSITE c4 
                    |--->--->from BOOK_STORE tb_2_ 
                    |--->--->where tb_2_.NAME like ?
                    |--->) tb_2_ 
                    |--->where tb_2_.c2 like ?
                    |) tb_1_ 
                    |where tb_1_.c2 like ?""".trimMargin()
            )
            rows("""["MANNING"]""")
        }
    }

    @Test
    fun testUnionBaseQuery() {
        val union = baseTableSymbol {
            sqlClient.createBaseQuery(BookStore::class) {
                where(table.name eq "O'REILLY")
                selections.add(table.name)
            } union sqlClient.createBaseQuery(BookStore::class) {
                where(table.name eq "O'REILLY")
                selections.add(table.name)
            }
        }
        executeAndExpect(
            sqlClient.createQuery(union) {
                select(table._1)
            }
        ) {
            sql(
                """select tb_1_.c1 
                    |from (
                    |--->select tb_2_.NAME c1 
                    |--->from BOOK_STORE tb_2_ 
                    |--->where tb_2_.NAME = ? 
                    |--->union 
                    |--->select tb_2_.NAME c1 
                    |--->from BOOK_STORE tb_2_ 
                    |--->where tb_2_.NAME = ?
                    |) tb_1_""".trimMargin()
            )
            rows("""["O'REILLY"]""")
        }
    }

    @Test
    fun testIntersectBaseQuery() {
        val intersect = baseTableSymbol {
            sqlClient.createBaseQuery(BookStore::class) {
                selections.add(table.name)
            } intersect sqlClient.createBaseQuery(BookStore::class) {
                where(table.name eq "O'REILLY")
                selections.add(table.name)
            }
        }
        executeAndExpect(
            sqlClient.createQuery(intersect) {
                select(table._1)
            }
        ) {
            sql(
                """select tb_1_.c1 
                    |from (
                    |--->select tb_2_.NAME c1 
                    |--->from BOOK_STORE tb_2_ 
                    |--->intersect 
                    |--->select tb_2_.NAME c1 
                    |--->from BOOK_STORE tb_2_ 
                    |--->where tb_2_.NAME = ?
                    |) tb_1_""".trimMargin()
            )
            rows("""["O'REILLY"]""")
        }
    }

    @Test
    fun testMinusBaseQuery() {
        val minus = baseTableSymbol {
            sqlClient.createBaseQuery(BookStore::class) {
                selections.add(table.name)
            } minus sqlClient.createBaseQuery(BookStore::class) {
                where(table.name eq "O'REILLY")
                selections.add(table.name)
            }
        }
        executeAndExpect(
            sqlClient.createQuery(minus) {
                select(table._1)
            }
        ) {
            sql(
                """select tb_1_.c1 
                    |from (
                    |--->select tb_2_.NAME c1 
                    |--->from BOOK_STORE tb_2_ 
                    |--->minus 
                    |--->select tb_2_.NAME c1 
                    |--->from BOOK_STORE tb_2_ 
                    |--->where tb_2_.NAME = ?
                    |) tb_1_""".trimMargin()
            )
            rows("""["MANNING"]""")
        }
    }
}
