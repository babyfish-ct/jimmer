package org.babyfish.jimmer.sql.kt.model.classic.author

import org.babyfish.jimmer.Formula
import org.babyfish.jimmer.sql.*
import org.babyfish.jimmer.sql.kt.model.classic.book.Book

@Entity
interface Author {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    val id: Long

    @Key
    val firstName: String

    @Key
    val lastName: String

    @Formula(dependencies = ["firstName", "lastName"])
    val fullName: String
        get() = "$firstName $lastName"

    @Formula(sql = "length(%alias.FIRST_NAME) + length(%alias.LAST_NAME)")
    val fullNameLength: Int

    @Formula(sql = "concat(%alias.FIRST_NAME, ' ', %alias.LAST_NAME)")
    val fullName2: String

    val gender: Gender

    @ManyToMany(mappedBy = "authors")
    val books: List<Book>
}
