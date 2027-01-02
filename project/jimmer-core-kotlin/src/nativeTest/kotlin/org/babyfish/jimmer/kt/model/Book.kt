package org.babyfish.jimmer.kt.model

import org.babyfish.jimmer.Immutable

@Immutable
interface Book {
    val name: String
    val edition: Int
    val createdTime: String
    val store: BookStore?
    val authors: List<Author>
}
