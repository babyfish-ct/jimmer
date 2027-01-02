package org.babyfish.jimmer.kt.common.model

import org.babyfish.jimmer.Immutable

@Immutable
interface CommonAuthor {
    val firstName: String
    val lastName: String
    val fullName: String
        get() = "$firstName $lastName"
}
