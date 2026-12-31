package org.babyfish.jimmer.sql.kt.model.classic.book

import org.babyfish.jimmer.sql.*
import org.babyfish.jimmer.sql.kt.model.classic.author.Author
import org.babyfish.jimmer.sql.kt.model.classic.store.BookStore

@Entity
@KeyUniqueConstraint
interface Book {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    val id: Long

    @Key
    val name: String

    @Key
    val edition: Int

    val price: Double

    @ManyToOne
    val store: BookStore?

    @ManyToMany
    @JoinTable
    val authors: List<Author>

    @IdView
    val storeId: Long?
}
