package org.babyfish.jimmer.sql.kt.common.model.inheritance.singletable

import org.babyfish.jimmer.sql.DiscriminatorValue
import org.babyfish.jimmer.sql.Entity

@Entity
@DiscriminatorValue("ORG")
interface Organization : Client {

    val taxCode: String
}
