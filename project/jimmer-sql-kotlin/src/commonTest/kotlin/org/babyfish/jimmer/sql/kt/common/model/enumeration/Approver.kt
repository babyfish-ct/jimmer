package org.babyfish.jimmer.sql.kt.common.model.enumeration

import org.babyfish.jimmer.sql.DatabaseValidationIgnore
import org.babyfish.jimmer.sql.Entity
import org.babyfish.jimmer.sql.Id
import org.babyfish.jimmer.sql.Table

@DatabaseValidationIgnore
@Entity
@Table(name = "COMMON_APPROVER")
interface Approver {

    @Id
    val id: Long

    val name: String

    val gender: Gender?
}
