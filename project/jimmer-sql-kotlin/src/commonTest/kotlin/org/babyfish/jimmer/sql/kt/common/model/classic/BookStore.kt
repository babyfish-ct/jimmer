package org.babyfish.jimmer.sql.kt.common.model.classic

import org.babyfish.jimmer.sql.Entity
import org.babyfish.jimmer.sql.GeneratedValue
import org.babyfish.jimmer.sql.GenerationType
import org.babyfish.jimmer.sql.Id
import org.babyfish.jimmer.sql.Key
import org.babyfish.jimmer.sql.OneToMany
import org.babyfish.jimmer.sql.Table
import org.babyfish.jimmer.sql.Version

@Entity
@Table(name = "COMMON_BOOK_STORE")
interface BookStore {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    val id: Long

    @Key
    val name: String

    @Version
    val version: Int

    val website: String?

    @OneToMany(mappedBy = "store")
    val books: List<Book>
}
