package org.babyfish.jimmer.sql.kt.common.model.inheritance

import org.babyfish.jimmer.sql.Entity
import org.babyfish.jimmer.sql.GeneratedValue
import org.babyfish.jimmer.sql.GenerationType
import org.babyfish.jimmer.sql.Id
import org.babyfish.jimmer.sql.Table

@Entity
@Table(name = "COMMON_PERMISSION")
interface Permission : PermissionBase {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    val id: Long
}
