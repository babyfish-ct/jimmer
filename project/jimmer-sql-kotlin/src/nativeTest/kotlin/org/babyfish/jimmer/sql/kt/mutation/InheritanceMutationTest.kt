package org.babyfish.jimmer.sql.kt.mutation

import org.babyfish.jimmer.kt.new
import org.babyfish.jimmer.sql.ast.mutation.SaveMode
import org.babyfish.jimmer.sql.kt.ast.expression.eq
import org.babyfish.jimmer.sql.kt.common.AbstractMutationTest
import org.babyfish.jimmer.sql.kt.model.inheritance.joinedtable.*
import org.babyfish.jimmer.sql.kt.model.inheritance.singletable.*
import org.babyfish.jimmer.sql.kt.filter.KFilter
import org.babyfish.jimmer.sql.kt.filter.KFilterArgs
import org.babyfish.jimmer.sql.kt.ast.expression.ne
import org.babyfish.jimmer.sql.kt.model.inheritance.Role
import org.babyfish.jimmer.sql.kt.model.inheritance.id
import org.babyfish.jimmer.sql.kt.model.inheritance.name
import org.babyfish.jimmer.sql.kt.ast.expression.eq as eqExpr
import org.babyfish.jimmer.sql.kt.model.inheritance.joinedtable.*
import org.babyfish.jimmer.sql.kt.model.inheritance.singletable.*
import org.babyfish.jimmer.sql.kt.model.inheritance.joinedtable.KOrganization as JoinedOrganization
import org.babyfish.jimmer.sql.kt.model.inheritance.singletable.KOrganization as SingleOrganization
import kotlin.test.Test

class InheritanceMutationTest : AbstractMutationTest() {

    @Test
    fun testInsertSingleTableDerived() {
        connectAndExpect({
            val result = sqlClient.entities.forConnection(it).save(
                new(SingleOrganization::class).by {
                    id = 300L
                    name = "New Single Org"
                    taxCode = "NEW-SINGLE"
                }
            ) {
                setMode(SaveMode.INSERT_ONLY)
            }
            val org = it.let { con ->
                sqlClient.entities.forConnection(con).findById(SingleOrganization::class, 300L)
            }
            "${result.totalAffectedRowCount}:${org?.id}:${org?.name}:${org?.taxCode}:${org?.type}"
        }) {
            repeat(2) { statement {} }
            value("1:300:New Single Org:NEW-SINGLE:ORG")
        }
    }

    @Test
    fun testInsertJoinedDerived() {
        connectAndExpect({
            val result = sqlClient.entities.forConnection(it).save(
                new(JoinedOrganization::class).by {
                    id = 700L
                    name = "New Joined Org"
                    taxCode = "NEW-JOINED"
                }
            ) {
                setMode(SaveMode.INSERT_ONLY)
            }
            val org = it.let { con ->
                sqlClient.entities.forConnection(con).findById(JoinedOrganization::class, 700L)
            }
            "${result.totalAffectedRowCount}:${org?.id}:${org?.name}:${org?.taxCode}:${org?.type}"
        }) {
            repeat(3) { statement {} }
            value("2:700:New Joined Org:NEW-JOINED:ORG")
        }
    }

    @Test
    fun testUpdateJoinedDerived() {
        connectAndExpect({
            val result = sqlClient.entities.forConnection(it).save(
                new(JoinedOrganization::class).by {
                    id = 200L
                    name = "Globex Updated"
                    taxCode = "GLOBEX-UPDATED"
                }
            ) {
                setMode(SaveMode.UPDATE_ONLY)
            }
            val org = it.let { con ->
                sqlClient.entities.forConnection(con).findById(JoinedOrganization::class, 200L)
            }
            "${result.totalAffectedRowCount}:${org?.name}:${org?.taxCode}"
        }) {
            repeat(3) { statement {} }
            value("2:Globex Updated:GLOBEX-UPDATED")
        }
    }

    @Test
    fun testDeleteJoinedDerived() {
        connectAndExpect({
            val deleted = sqlClient.createDelete(JoinedOrganization::class) {
                where(table.id eq 200L)
            }.execute(it)
            val found = it.let { con ->
                sqlClient.entities.forConnection(con).findById(JoinedOrganization::class, 200L)
            }
            "$deleted:${found?.id}"
        }) {
            repeat(3) { statement {} }
            value("2:null")
        }
    }

    @Test
    fun testFilteredDelete() {
        connectAndExpect({
            val filter = object : KFilter<Role> {
                override fun filter(args: KFilterArgs<Role>) {
                    args.where(args.table.name ne "r_1")
                }
            }
            sqlClient.filters { register(Role::class, filter) }
            val deleted = sqlClient.createDelete(Role::class) {
                where(table.id eq 100L)
            }.execute(it)
            sqlClient.filters { disable(filter) }
            val remaining = sqlClient.entities.forConnection(it).findById(Role::class, 100L)
            "$deleted:${remaining?.name}"
        }) {
            repeat(2) { statement {} }
            value("0:r_1")
        }
    }

    @Test
    fun testDeleteSingleTableDerived() {
        connectAndExpect({
            val deleted = sqlClient.createDelete(SingleOrganization::class) {
                where(table.id eq 102L)
            }.execute(it)
            val deletedOrg = it.let { con ->
                sqlClient.entities.forConnection(con).findById(SingleOrganization::class, 102L)
            }
            val keptOrg = it.let { con ->
                sqlClient.entities.forConnection(con).findById(SingleOrganization::class, 100L)
            }
            "$deleted:${deletedOrg?.id}:${keptOrg?.id}"
        }) {
            repeat(3) { statement {} }
            value("1:null:100")
        }
    }
}
