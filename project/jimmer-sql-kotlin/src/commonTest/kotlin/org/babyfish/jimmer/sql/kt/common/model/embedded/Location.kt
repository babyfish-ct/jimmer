package org.babyfish.jimmer.sql.kt.common.model.embedded

import org.babyfish.jimmer.sql.Embeddable

@Embeddable
interface Location {

    val host: String

    val port: Int?
}
