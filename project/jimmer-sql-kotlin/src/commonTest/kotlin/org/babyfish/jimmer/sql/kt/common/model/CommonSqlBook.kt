package org.babyfish.jimmer.sql.kt.common.model

import org.babyfish.jimmer.sql.Column
import org.babyfish.jimmer.sql.Entity
import org.babyfish.jimmer.sql.Id
import org.babyfish.jimmer.sql.LogicalDeleted
import org.babyfish.jimmer.sql.ManyToOne
import org.babyfish.jimmer.sql.Table

enum class CommonSqlBookState {
    ACTIVE,
    DELETED
}

@Entity
@Table(name = "COMMON_SQL_BOOK")
interface CommonSqlBook {
    @Id
    val bookId: Long

    @Column(name = "BOOK_NAME")
    val bookName: String

    @Column(name = "BOOK_EDITION")
    val bookEdition: Int

    val bookDescription: String?

    @LogicalDeleted("DELETED")
    val bookState: CommonSqlBookState

    @ManyToOne
    val store: CommonSqlBookStore?
}
