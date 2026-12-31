@file:OptIn(kotlin.uuid.ExperimentalUuidApi::class)

package org.babyfish.jimmer.sql.kt.sqlite

import org.babyfish.jimmer.sql.Entity
import org.babyfish.jimmer.sql.Id
import org.babyfish.jimmer.sql.IdView
import org.babyfish.jimmer.sql.JoinTable
import org.babyfish.jimmer.sql.ManyToMany
import org.babyfish.jimmer.sql.ManyToOne
import org.babyfish.jimmer.sql.Table
import kotlin.uuid.Uuid

@Entity
@Table(name = "BOOK")
interface Book {
    @Id
    val id: Uuid
    val name: String
    val edition: Int
    val price: Double
    @ManyToOne
    val store: BookStore?
    @IdView
    val storeId: Uuid?
    @ManyToMany
    @JoinTable(
        name = "BOOK_AUTHOR_MAPPING",
        joinColumnName = "BOOK_ID",
        inverseJoinColumnName = "AUTHOR_ID"
    )
    val authors: List<Author>
}
