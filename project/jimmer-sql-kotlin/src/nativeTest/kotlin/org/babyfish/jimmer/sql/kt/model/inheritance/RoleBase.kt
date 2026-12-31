package org.babyfish.jimmer.sql.kt.model.inheritance

import org.babyfish.jimmer.sql.ManyToMany
import org.babyfish.jimmer.sql.MappedSuperclass
import org.babyfish.jimmer.sql.OneToMany
import org.babyfish.jimmer.sql.IdView

@MappedSuperclass
interface RoleBase : NamedEntity {

    @OneToMany(mappedBy = "role")
    val permissions: List<Permission>

    @IdView("permissions")
    val permissionIds: List<Long>
}
