package org.babyfish.jimmer.sql.kt.query

import org.babyfish.jimmer.sql.kt.ast.expression.eq
import org.babyfish.jimmer.sql.kt.common.AbstractQueryTest
import org.babyfish.jimmer.sql.kt.model.classic.author.Author
import org.babyfish.jimmer.sql.kt.model.classic.author.*
import kotlin.test.Test

class FormulaTest : AbstractQueryTest() {

    @Test
    fun testFetchKotlinFormula() {
        executeAndExpect(
            sqlClient.createQuery(Author::class) {
                where(table.firstName eq "Alex")
                select(
                    table.fetchBy {
                        fullName()
                    }
                )
            }
        ) {
            statement(0).sql(
                """select tb_1_.ID, tb_1_.FIRST_NAME, tb_1_.LAST_NAME 
                    |from AUTHOR tb_1_ 
                    |where tb_1_.FIRST_NAME = ?""".trimMargin()
            )
            rows(
                """[
                    |--->{
                    |--->--->"id":2,
                    |--->--->"fullName":"Alex Banks"
                    |--->}
                    |]""".trimMargin()
            )
        }
    }

    @Test
    fun testFetchSqlFormula() {
        executeAndExpect(
            sqlClient.createQuery(Author::class) {
                where(table.firstName eq "Alex")
                select(
                    table.fetchBy {
                        fullName2()
                    }
                )
            }
        ) {
            statement(0).sql(
                """select tb_1_.ID, concat(tb_1_.FIRST_NAME, ' ', tb_1_.LAST_NAME) 
                    |from AUTHOR tb_1_ 
                    |where tb_1_.FIRST_NAME = ?""".trimMargin()
            )
            rows("[{\"id\":2,\"fullName2\":\"Alex Banks\"}]")
        }
    }

    @Test
    fun testSqlFormulaWithBlank() {
        executeAndExpect(
            sqlClient.createQuery(Author::class) {
                where(table.firstName eq "Alex")
                select(
                    table.fetchBy {
                        fullNameLength()
                    }
                )
            }
        ) {
            statement(0).sql(
                """select tb_1_.ID, length(tb_1_.FIRST_NAME) + length(tb_1_.LAST_NAME) 
                    |from AUTHOR tb_1_ 
                    |where tb_1_.FIRST_NAME = ?""".trimMargin()
            )
            rows("[{\"id\":2,\"fullNameLength\":9}]")
        }
    }

    @Test
    fun testQueryBySqlFormula() {
        executeAndExpect(
            sqlClient.createQuery(Author::class) {
                where(table.fullName2 eq "Alex Banks")
                select(table)
            }
        ) {
            statement(0).sql(
                """select tb_1_.ID, tb_1_.FIRST_NAME, tb_1_.LAST_NAME, tb_1_.GENDER 
                    |from AUTHOR tb_1_ 
                    |where concat(tb_1_.FIRST_NAME, ' ', tb_1_.LAST_NAME) = ?""".trimMargin()
            )
            rows("[{\"id\":2,\"firstName\":\"Alex\",\"lastName\":\"Banks\",\"gender\":\"MALE\"}]")
        }
    }
}
