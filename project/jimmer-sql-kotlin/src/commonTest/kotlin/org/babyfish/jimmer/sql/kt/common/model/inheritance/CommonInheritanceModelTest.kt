package org.babyfish.jimmer.sql.kt.common.model.inheritance

import kotlinx.datetime.LocalDateTime
import org.babyfish.jimmer.kt.new
import org.babyfish.jimmer.meta.ImmutablePropCategory
import org.babyfish.jimmer.meta.hasDerivedTypes
import org.babyfish.jimmer.meta.isAssignableFrom
import org.babyfish.jimmer.runtime.ImmutableSpi
import org.babyfish.jimmer.sql.kt.common.model.inheritance.dto.RoleView
import org.babyfish.jimmer.sql.kt.common.model.inheritance.dto.RoleWithMappedSuperclassFragmentView
import org.babyfish.jimmer.sql.kt.common.model.inheritance.singletable.Client
import org.babyfish.jimmer.sql.kt.common.model.inheritance.singletable.ClientProject
import org.babyfish.jimmer.sql.kt.common.model.inheritance.singletable.ClientProjectProps
import org.babyfish.jimmer.sql.kt.common.model.inheritance.singletable.ClientProps
import org.babyfish.jimmer.sql.kt.common.model.inheritance.singletable.Organization
import org.babyfish.jimmer.sql.kt.common.model.inheritance.singletable.OrganizationProps
import org.babyfish.jimmer.sql.kt.common.model.inheritance.singletable.Person
import org.babyfish.jimmer.sql.kt.common.model.inheritance.singletable.PersonProps
import org.babyfish.jimmer.sql.kt.common.model.inheritance.singletable.by
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

private val TIME: LocalDateTime = LocalDateTime.parse("2024-01-02T03:04:05")

private fun permission(
    id: Long = 10L,
    name: String = "READ",
    deleted: Boolean = false
): Permission = new(Permission::class).by {
    this.id = id
    this.name = name
    this.deleted = deleted
    this.createdTime = TIME
    this.modifiedTime = TIME
}

private fun role(
    id: Long = 1L,
    name: String = "admin",
    deleted: Boolean = false,
    permissions: List<Permission> = listOf(permission())
): Role = new(Role::class).by {
    this.id = id
    this.name = name
    this.deleted = deleted
    this.createdTime = TIME
    this.modifiedTime = TIME
    this.permissions = permissions
}

class CommonInheritanceModelTest {

    @Test
    fun testMappedSuperclassMetadata() {
        val roleType = (role() as ImmutableSpi).__type()
        val superTypes = roleType.superTypes + roleType.allTypes.filter { it !== roleType }
        assertTrue(roleType.isEntity)
        assertTrue(superTypes.any { !it.isEntity })
        assertTrue(superTypes.any { it.isMappedSuperclass && it.props.containsKey("name") })
        assertTrue(superTypes.any { it.isMappedSuperclass && it.props.containsKey("permissions") })
        assertEquals(
            setOf("id", "name", "deleted", "createdTime", "modifiedTime", "permissions", "permissionIds"),
            roleType.props.keys
        )
        assertEquals("id", roleType.idProp.name)
        assertEquals(ImmutablePropCategory.SCALAR, roleType.getProp("deleted").category)
        assertEquals(ImmutablePropCategory.REFERENCE_LIST, roleType.getProp("permissions").category)
        assertEquals(ImmutablePropCategory.SCALAR_LIST, roleType.getProp("permissionIds").category)
        assertEquals("permissionIds", roleType.getProp("permissionIds").name)
        assertTrue(roleType.superTypes.isNotEmpty())
        assertEquals("name", RoleProps.NAME.unwrap().name)
        assertEquals("deleted", RoleProps.DELETED.unwrap().name)
        assertEquals("permissionIds", RoleProps.PERMISSION_IDS.unwrap().name)
    }

    @Test
    fun testRoleAndPermissionEntities() {
        val role = role()
        val permission = permission()
        assertEquals("admin", role.name)
        assertFalse(role.deleted)
        assertEquals(TIME, role.createdTime)
        assertEquals(TIME, role.modifiedTime)
        assertEquals(1, role.permissions.size)
        assertEquals(listOf(10L), role.permissionIds)
        assertEquals("READ", permission.name)
        assertEquals(TIME, permission.modifiedTime)
        val roleType = (role as ImmutableSpi).__type()
        assertEquals(setOf("id", "name", "deleted", "createdTime", "modifiedTime", "role"), (permission as ImmutableSpi).__type().props.keys)
        val permissionType = (permission as ImmutableSpi).__type()
        assertEquals(ImmutablePropCategory.REFERENCE, permissionType.getProp("role").category)
        assertEquals(null, permissionType.getProp("role").mappedBy)
        assertEquals("role", roleType.getProp("permissions").mappedBy?.name)
    }

    @Test
    fun testRoleViewDtos() {
        val role = role()
        val view = RoleView(role)
        assertEquals(1L, view.id)
        assertEquals("admin", view.name)
        assertFalse(view.deleted)
        assertEquals(TIME, view.createdTime)
        assertEquals(TIME, view.modifiedTime)
        assertEquals(listOf(10L), view.permissionIds)
        assertNotNull(RoleView.METADATA)

        val direct = RoleView(2L, "user", true, TIME, TIME, listOf(20L, 21L))
        val copy = direct.copy(name = "copy")
        assertEquals("copy", copy.name)
        assertEquals("user", direct.name)
        assertEquals(direct, RoleView(2L, "user", true, TIME, TIME, listOf(20L, 21L)))
        assertEquals(direct.hashCode(), RoleView(2L, "user", true, TIME, TIME, listOf(20L, 21L)).hashCode())
        assertTrue(direct.toString().contains("RoleView("))
        val entity = direct.toEntity()
        assertEquals(2L, entity.id)
        assertEquals("user", entity.name)
        assertEquals(true, entity.deleted)
        assertEquals(TIME, entity.createdTime)
        assertEquals(listOf(20L, 21L), entity.permissions.map { it.id })

        val fragment = RoleWithMappedSuperclassFragmentView("admin", TIME, TIME, 1L)
        assertEquals("admin", fragment.name)
        assertEquals(1L, fragment.id)
        assertEquals(TIME, fragment.createdTime)
        val fragmentCopy = fragment.copy(id = 2L)
        assertEquals(2L, fragmentCopy.id)
        assertEquals(1L, fragment.id)
        val fragmentEntity = fragment.toEntity()
        assertEquals(1L, fragmentEntity.id)
        assertEquals("admin", fragmentEntity.name)
        assertEquals(TIME, fragmentEntity.modifiedTime)
        assertNotNull(RoleWithMappedSuperclassFragmentView.METADATA)
    }

    @Test
    fun testSingleTableInheritanceMetadata() {
        val organization = new(Organization::class).by {
            id = 1L
            name = "Acme"
            taxCode = "TAX-1"
        }
        val person = new(Person::class).by {
            id = 2L
            name = "Alex"
            firstName = "Alex"
            lastName = "Banks"
        }
        val clientType = ClientProps.TYPE.unwrap().declaringType
        val organizationType = (organization as ImmutableSpi).__type()
        val personType = (person as ImmutableSpi).__type()
        assertEquals(setOf("id", "type", "name"), clientType.props.keys)
        assertEquals(setOf("id", "type", "name", "taxCode"), organizationType.props.keys)
        assertEquals(setOf("id", "type", "name", "firstName", "lastName"), personType.props.keys)
        assertTrue(organizationType.isEntity)
        assertTrue(personType.isEntity)
        assertTrue(clientType.hasDerivedTypes())
        assertTrue(clientType.isAssignableFrom(organizationType))
        assertTrue(clientType.isAssignableFrom(personType))
        assertFalse(organizationType.isAssignableFrom(personType))
        assertEquals("type", ClientProps.TYPE.unwrap().name)
        assertEquals("taxCode", OrganizationProps.TAX_CODE.unwrap().name)
        assertEquals("firstName", PersonProps.FIRST_NAME.unwrap().name)
        assertEquals(ImmutablePropCategory.SCALAR, clientType.getProp("type").category)
    }

    @Test
    fun testSingleTableEntityValues() {
        val organization = new(Organization::class).by {
            id = 1L
            name = "Acme"
            taxCode = "TAX-1"
        }
        val person = new(Person::class).by {
            id = 2L
            name = "Alex"
            firstName = "Alex"
            lastName = "Banks"
        }
        assertEquals(1L, organization.id)
        assertEquals("Acme", organization.name)
        assertEquals("TAX-1", organization.taxCode)
        assertEquals(2L, person.id)
        assertEquals("Alex", person.name)
        assertEquals("Alex", person.firstName)
        assertEquals("Banks", person.lastName)
    }

    @Test
    fun testClientProjectMetadataAndEntity() {
        val project = new(ClientProject::class).by {
            id = 1L
            name = "Project"
            client = new(Organization::class).by {
                id = 1L
                name = "Acme"
                taxCode = "TAX-1"
            }
            participants = listOf<Client>(
                new(Organization::class).by {
                    id = 1L
                    name = "Acme"
                    taxCode = "TAX-1"
                },
                new(Person::class).by {
                    id = 2L
                    name = "Alex"
                    firstName = "Alex"
                    lastName = "Banks"
                }
            )
        }
        assertEquals(1L, project.id)
        assertEquals("Project", project.name)
        assertEquals("Acme", project.client?.name)
        assertEquals(2, project.participants.size)
        assertEquals("Alex", project.participants[1].name)
        val type = (project as ImmutableSpi).__type()
        assertEquals(setOf("id", "name", "client", "participants"), type.props.keys)
        assertEquals(ImmutablePropCategory.REFERENCE, type.getProp("client").category)
        assertEquals(ImmutablePropCategory.REFERENCE_LIST, type.getProp("participants").category)
        assertEquals("client", ClientProjectProps.CLIENT.unwrap().name)
        assertEquals("participants", ClientProjectProps.PARTICIPANTS.unwrap().name)
    }
}
