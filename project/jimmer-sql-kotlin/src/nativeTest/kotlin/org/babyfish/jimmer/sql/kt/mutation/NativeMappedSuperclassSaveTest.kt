package org.babyfish.jimmer.sql.kt.mutation

import kotlinx.datetime.LocalDateTime
import org.babyfish.jimmer.compat.PlatformClass
import org.babyfish.jimmer.kt.isLoaded
import org.babyfish.jimmer.kt.new
import org.babyfish.jimmer.sql.DraftInterceptor
import org.babyfish.jimmer.sql.meta.UserIdGenerator
import org.babyfish.jimmer.sql.kt.KSqlClient
import org.babyfish.jimmer.sql.kt.common.AbstractMutationTest
import org.babyfish.jimmer.sql.kt.model.inheritance.NamedEntity
import org.babyfish.jimmer.sql.kt.model.inheritance.NamedEntityDraft
import org.babyfish.jimmer.sql.kt.model.inheritance.Permission
import org.babyfish.jimmer.sql.kt.model.inheritance.Role
import org.babyfish.jimmer.sql.kt.model.inheritance.by
import org.babyfish.jimmer.sql.kt.model.inheritance.addBy
import org.babyfish.jimmer.sql.kt.model.inheritance.deleted
import org.babyfish.jimmer.sql.kt.model.inheritance.name
import org.babyfish.jimmer.sql.kt.model.inheritance.permissions
import kotlin.test.Test

private class NativePreparedIdGenerator<T>(vararg ids: T) : UserIdGenerator<T> {
    private val values = ids.toList()
    private var index = 0
    override fun generate(entityType: PlatformClass<*>?): T = values[index++]
}

private object NativeNamedEntityInterceptor : DraftInterceptor<NamedEntity, NamedEntityDraft> {
    private val createdTime = LocalDateTime.parse("2022-10-03T00:00:00")
    private val modifiedTime = LocalDateTime.parse("2022-10-03T00:10:00")

    override fun beforeSave(draft: NamedEntityDraft, original: NamedEntity?) {
        if (!isLoaded(draft, NamedEntity::deleted)) {
            draft.deleted = false
        }
        if (!isLoaded(draft, NamedEntity::modifiedTime)) {
            draft.modifiedTime = modifiedTime
        }
        if (original == null && !isLoaded(draft, NamedEntity::createdTime)) {
            draft.createdTime = createdTime
        }
    }
}

class NativeMappedSuperclassSaveTest : AbstractMutationTest() {

    private fun client(): KSqlClient = sqlClient {
        setIdGenerator(Role::class, NativePreparedIdGenerator(101L))
        setIdGenerator(Permission::class, NativePreparedIdGenerator(101L, 102L))
        addDraftInterceptor(NativeNamedEntityInterceptor)
    }

    @Test
    fun testSaveRoleAndPermissions() {
        connectAndExpect({
            val client = client()
            val result = client.entities.forConnection(it).save(
                new(Role::class).by {
                    name = "role"
                    permissions().addBy {
                        name = "permission-1"
                    }
                    permissions().addBy {
                        name = "permission-2"
                    }
                }
            )
            val saved = result.modifiedEntity
            val permissions = saved.permissions.joinToString(",") {
                "${it.id}:${it.name}:${it.deleted}:${it.createdTime}:${it.modifiedTime}"
            }
            val persistedRole = client.entities.forConnection(it).findById(Role::class, 101L)
            val persistedPermission = client.entities.forConnection(it).findById(Permission::class, 101L)
            "${saved.id}:${saved.name}:${saved.deleted}:${saved.createdTime}:${saved.modifiedTime}|$permissions|" +
                "${persistedRole?.id}:${persistedRole?.name}:${persistedRole?.deleted}:${persistedRole?.createdTime}:${persistedRole?.modifiedTime}|" +
                "${persistedPermission?.id}:${persistedPermission?.name}:${persistedPermission?.deleted}:${persistedPermission?.createdTime}:${persistedPermission?.modifiedTime}"
        }) {
            repeat(9) { statement {} }
            value("101:role:false:2022-10-03T00:00:2022-10-03T00:10|" +
                "101:permission-1:false:2022-10-03T00:00:2022-10-03T00:10," +
                "102:permission-2:false:2022-10-03T00:00:2022-10-03T00:10|" +
                "101:role:false:2022-10-03T00:00:2022-10-03T00:10|" +
                "101:permission-1:false:2022-10-03T00:00:2022-10-03T00:10")
        }
    }
}
