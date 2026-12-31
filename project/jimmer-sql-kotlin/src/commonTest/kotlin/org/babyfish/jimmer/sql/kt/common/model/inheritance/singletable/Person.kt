package org.babyfish.jimmer.sql.kt.common.model.inheritance.singletable

import org.babyfish.jimmer.sql.Entity

@Entity
interface Person : Client {

    val firstName: String

    val lastName: String
}
