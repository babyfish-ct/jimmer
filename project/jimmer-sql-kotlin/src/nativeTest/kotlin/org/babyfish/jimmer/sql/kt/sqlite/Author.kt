@file:OptIn(kotlin.uuid.ExperimentalUuidApi::class)

package org.babyfish.jimmer.sql.kt.sqlite

import org.babyfish.jimmer.sql.Entity
import org.babyfish.jimmer.sql.Id
import org.babyfish.jimmer.sql.ManyToMany
import org.babyfish.jimmer.sql.Table
import kotlin.uuid.Uuid

@Entity
@Table(name = "AUTHOR")
interface Author {
    @Id
    val id: Uuid
    val firstName: String
    val lastName: String
    val gender: Gender
    @ManyToMany(mappedBy = "authors")
    val books: List<Book>
}
