package org.babyfish.jimmer.sql.kt.impl

import org.babyfish.jimmer.sql.Entity
import org.babyfish.jimmer.sql.Id
import org.babyfish.jimmer.sql.JoinTable
import org.babyfish.jimmer.sql.ManyToMany
import org.babyfish.jimmer.sql.Table

@Entity
@Table(name = "NATIVE_ASSOC_BOOK")
interface NativeAssocBook {
    @Id
    val id: Long
    val name: String
    @ManyToMany
    @JoinTable(
        name = "NATIVE_ASSOC_BOOK_AUTHOR",
        joinColumnName = "BOOK_ID",
        inverseJoinColumnName = "AUTHOR_ID"
    )
    val authors: List<NativeAssocAuthor>
}
