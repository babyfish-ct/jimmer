package org.babyfish.jimmer.kt.common.model

import org.babyfish.jimmer.Immutable

@Immutable
interface CommonBook {
    val name: String
    val edition: Int
    val createdTime: String
    val store: CommonBookStore?
    val authors: List<CommonAuthor>
}
