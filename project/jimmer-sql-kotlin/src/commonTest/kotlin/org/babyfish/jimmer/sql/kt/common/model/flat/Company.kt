package org.babyfish.jimmer.sql.kt.common.model.flat

import org.babyfish.jimmer.sql.DatabaseValidationIgnore
import org.babyfish.jimmer.sql.Entity
import org.babyfish.jimmer.sql.Id
import org.babyfish.jimmer.sql.Key
import org.babyfish.jimmer.sql.ManyToOne
import org.babyfish.jimmer.sql.Table

@Entity
@Table(name = "COMMON_FLAT_COMPANY")
@DatabaseValidationIgnore
interface Company {

    @Id
    val id: Long

    @Key
    val companyName: String

    @Key
    @ManyToOne
    val street: Street

    val value: Int
}
