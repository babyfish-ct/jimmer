package org.babyfish.jimmer.sql.kt.common.model.inheritance

import kotlinx.datetime.LocalDateTime
import org.babyfish.jimmer.sql.Key
import org.babyfish.jimmer.sql.LogicalDeleted
import org.babyfish.jimmer.sql.MappedSuperclass

@MappedSuperclass
interface NamedEntity {

    @Key
    val name: String

    @LogicalDeleted("true")
    val deleted: Boolean

    val createdTime: LocalDateTime

    val modifiedTime: LocalDateTime
}
