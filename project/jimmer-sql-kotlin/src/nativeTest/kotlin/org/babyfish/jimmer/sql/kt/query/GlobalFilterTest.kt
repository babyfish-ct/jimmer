package org.babyfish.jimmer.sql.kt.query

import org.babyfish.jimmer.sql.kt.KSqlClient
import org.babyfish.jimmer.sql.kt.common.AbstractQueryTest
import org.babyfish.jimmer.sql.kt.ast.expression.eq
import org.babyfish.jimmer.sql.kt.ast.expression.ne
import org.babyfish.jimmer.sql.kt.filter.KFilter
import org.babyfish.jimmer.sql.kt.filter.KFilterArgs
import org.babyfish.jimmer.sql.kt.model.inheritance.Permission
import org.babyfish.jimmer.sql.kt.model.inheritance.Role
import org.babyfish.jimmer.sql.kt.model.inheritance.fetchBy
import org.babyfish.jimmer.sql.kt.model.inheritance.id
import org.babyfish.jimmer.sql.kt.model.inheritance.name
import org.babyfish.jimmer.sql.kt.model.inheritance.permissions
import org.babyfish.jimmer.sql.runtime.LogicalDeletedBehavior
import kotlin.test.Test

class GlobalFilterTest : AbstractQueryTest() {

    private val reversedClient: KSqlClient
        get() = sqlClient.filters {
            setBehavior(LogicalDeletedBehavior.REVERSED)
        }

    @Test
    fun testQueryUndeletedRoleWithPermissions() {
        executeAndExpect(
            sqlClient.createQuery(Role::class) {
                select(
                    table.fetchBy {
                        allScalarFields()
                        deleted()
                        permissions {
                            allScalarFields()
                            deleted()
                        }
                    }
                )
            }
        ) {
            sql(
                """select tb_1_.ID, tb_1_.NAME, tb_1_.DELETED, tb_1_.CREATED_TIME, tb_1_.MODIFIED_TIME 
                    |from ROLE tb_1_ 
                    |where tb_1_.DELETED <> ?""".trimMargin()
            ).variables(true)
            statement(1).sql(
                """select tb_1_.ID, tb_1_.NAME, tb_1_.DELETED, tb_1_.CREATED_TIME, tb_1_.MODIFIED_TIME 
                    |from PERMISSION tb_1_ 
                    |where tb_1_.ROLE_ID = ? and tb_1_.DELETED <> ?""".trimMargin()
            ).variables(100L, true)
            rows(
                """[{
                    |--->"name":"r_1",
                    |--->"deleted":false,
                    |--->"createdTime":"2022-10-03 00:00:00",
                    |--->"modifiedTime":"2022-10-03 00:10:00",
                    |--->"permissions":[{
                    |--->--->"name":"p_1",
                    |--->--->"deleted":false,
                    |--->--->"createdTime":"2022-10-03 00:00:00",
                    |--->--->"modifiedTime":"2022-10-03 00:10:00",
                    |--->--->"id":1000
                    |--->}],
                    |--->"id":100
                    |}]""".trimMargin()
            )
        }
    }

    @Test
    fun testCustomGlobalFilterAndReversedLogicalDeleted() {
        val client = sqlClient.filters {
            setBehavior(LogicalDeletedBehavior.REVERSED)
            register(Role::class, object : KFilter<Role> {
                override fun filter(args: KFilterArgs<Role>) {
                    args.where(args.table.name ne "r_1")
                }
            })
        }
        executeAndExpect(
            client.createQuery(Role::class) {
                select(table.fetchBy { name() })
            }
        ) {
            sql(
                """select tb_1_.ID, tb_1_.NAME 
                    |from ROLE tb_1_ 
                    |where tb_1_.NAME <> ? and tb_1_.DELETED = ?""".trimMargin()
            ).variables("r_1", true)
            rows("""[{"id":200,"name":"r_2"}]""")
        }
    }

    @Test
    fun testQueryReversedDeletedRole() {
        executeAndExpect(
            reversedClient.createQuery(Role::class) {
                select(table.fetchBy { allScalarFields() })
            }
        ) {
            sql(
                """select tb_1_.ID, tb_1_.NAME, tb_1_.DELETED, tb_1_.CREATED_TIME, tb_1_.MODIFIED_TIME 
                    |from ROLE tb_1_ 
                    |where tb_1_.DELETED = ?""".trimMargin()
            ).variables(true)
            rows(
                """[{
                    |--->"name":"r_2",
                    |--->"deleted":true,
                    |--->"createdTime":"2022-10-03 00:00:00",
                    |--->"modifiedTime":"2022-10-03 00:10:00",
                    |--->"id":200
                    |}]""".trimMargin()
            )
        }
    }

}
