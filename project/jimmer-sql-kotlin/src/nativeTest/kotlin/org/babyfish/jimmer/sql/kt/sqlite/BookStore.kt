@file:OptIn(kotlin.uuid.ExperimentalUuidApi::class)

package org.babyfish.jimmer.sql.kt.sqlite

import org.babyfish.jimmer.sql.Entity
import org.babyfish.jimmer.sql.Id
import org.babyfish.jimmer.sql.OneToMany
import org.babyfish.jimmer.sql.Table
import org.babyfish.jimmer.sql.Version
import kotlin.uuid.Uuid

@Entity
@Table(name = "BOOK_STORE")
interface BookStore {
    @Id
    val id: Uuid
    val name: String
    val website: String?
    @Version
    val version: Int
    @OneToMany(mappedBy = "store")
    val books: List<Book>
}
