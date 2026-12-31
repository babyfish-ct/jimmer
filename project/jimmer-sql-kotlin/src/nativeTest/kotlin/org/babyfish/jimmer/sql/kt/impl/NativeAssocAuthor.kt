package org.babyfish.jimmer.sql.kt.impl

import org.babyfish.jimmer.sql.Entity
import org.babyfish.jimmer.sql.Id
import org.babyfish.jimmer.sql.ManyToMany
import org.babyfish.jimmer.sql.Table

@Entity
@Table(name = "NATIVE_ASSOC_AUTHOR")
interface NativeAssocAuthor {
    @Id
    val id: Long
    val name: String
    @ManyToMany(mappedBy = "authors")
    val books: List<NativeAssocBook>
}
