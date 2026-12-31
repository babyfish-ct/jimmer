package org.babyfish.jimmer.sql.kt.common.model.classic

import org.babyfish.jimmer.sql.Entity
import org.babyfish.jimmer.sql.GeneratedValue
import org.babyfish.jimmer.sql.GenerationType
import org.babyfish.jimmer.sql.Id
import org.babyfish.jimmer.sql.IdView
import org.babyfish.jimmer.sql.JoinTable
import org.babyfish.jimmer.sql.Key
import org.babyfish.jimmer.sql.KeyUniqueConstraint
import org.babyfish.jimmer.sql.ManyToMany
import org.babyfish.jimmer.sql.ManyToOne
import org.babyfish.jimmer.sql.Table

@Entity
@Table(name = "COMMON_BOOK")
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
    @JoinTable(name = "COMMON_BOOK_AUTHOR_MAPPING")
    val authors: List<Author>

    @IdView
    val storeId: Long?
}
