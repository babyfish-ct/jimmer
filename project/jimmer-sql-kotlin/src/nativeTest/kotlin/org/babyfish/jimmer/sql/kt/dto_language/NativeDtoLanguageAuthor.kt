package org.babyfish.jimmer.sql.kt.dto_language

import org.babyfish.jimmer.sql.Entity
import org.babyfish.jimmer.sql.Id

@Entity
interface NativeDtoLanguageAuthor {
    @Id
    val nativeAuthorId: Long

    val nativeAuthorName: String
}
