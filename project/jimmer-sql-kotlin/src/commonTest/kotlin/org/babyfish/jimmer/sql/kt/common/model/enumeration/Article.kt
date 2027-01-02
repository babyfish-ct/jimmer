package org.babyfish.jimmer.sql.kt.common.model.enumeration

import org.babyfish.jimmer.sql.DatabaseValidationIgnore
import org.babyfish.jimmer.sql.Entity
import org.babyfish.jimmer.sql.Id
import org.babyfish.jimmer.sql.ManyToOne
import org.babyfish.jimmer.sql.Table

@DatabaseValidationIgnore
@Entity
@Table(name = "COMMON_ARTICLE")
interface Article {

    @Id
    val id: Long

    val name: String

    @ManyToOne
    val writer: Writer

    @ManyToOne
    val approver: Approver
}
