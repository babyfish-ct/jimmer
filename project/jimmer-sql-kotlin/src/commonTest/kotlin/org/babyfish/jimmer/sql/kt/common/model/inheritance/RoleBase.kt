package org.babyfish.jimmer.sql.kt.common.model.inheritance

import org.babyfish.jimmer.sql.IdView
import org.babyfish.jimmer.sql.MappedSuperclass
import org.babyfish.jimmer.sql.OneToMany

@MappedSuperclass
interface RoleBase : NamedEntity {

    @OneToMany(mappedBy = "role")
    val permissions: List<Permission>

    @IdView("permissions")
    val permissionIds: List<Long>
}
