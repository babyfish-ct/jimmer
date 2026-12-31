package org.babyfish.jimmer.sql.kt.model.inheritance

import org.babyfish.jimmer.sql.Key
import org.babyfish.jimmer.sql.LogicalDeleted
import org.babyfish.jimmer.sql.MappedSuperclass
import kotlinx.datetime.LocalDateTime

@MappedSuperclass
interface NamedEntity {

    @Key
    val name: String

    @LogicalDeleted("true")
    val deleted: Boolean

    val createdTime: LocalDateTime

    val modifiedTime: LocalDateTime
}
