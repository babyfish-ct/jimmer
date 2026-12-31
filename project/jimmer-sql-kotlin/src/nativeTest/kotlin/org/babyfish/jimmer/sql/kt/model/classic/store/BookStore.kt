package org.babyfish.jimmer.sql.kt.model.classic.store

import org.babyfish.jimmer.sql.*
import org.babyfish.jimmer.sql.kt.model.calc.BookStoreBookCountResolver
import org.babyfish.jimmer.sql.kt.model.calc.BookStoreNameWithVersionResolver
import org.babyfish.jimmer.sql.kt.model.calc.BookStoreResolverPropNameResolver
import org.babyfish.jimmer.sql.kt.model.classic.book.Book

@Entity
interface BookStore {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    val id: Long

    @Key
    val name: String

    @Version
    val version: Int

    @Transient(BookStoreNameWithVersionResolver::class)
    val nameWithVersion: String

    @Transient(BookStoreResolverPropNameResolver::class)
    val resolverPropName: String

    @Transient(BookStoreBookCountResolver::class)
    val bookCount: Int

    val website: String?

    @OneToMany(mappedBy = "store")
    val books: List<Book>
}
