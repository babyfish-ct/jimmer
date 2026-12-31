package org.babyfish.jimmer.sql.kt.dto_language

import org.babyfish.jimmer.sql.Entity
import org.babyfish.jimmer.sql.Id
import org.babyfish.jimmer.sql.ManyToOne

@Entity
interface NativeDtoLanguageBook {
    @Id
    val nativeBookId: Long

    val nativeBookName: String

    val nativeBookPrice: Int?

    @ManyToOne
    val nativeBookAuthor: NativeDtoLanguageAuthor?
}
