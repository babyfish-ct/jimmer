package org.babyfish.jimmer.sql.kt.common.model

import org.babyfish.jimmer.sql.Entity
import org.babyfish.jimmer.sql.Id
import org.babyfish.jimmer.sql.Table

@Entity
@Table(name = "COMMON_SQL_STORE")
interface CommonSqlBookStore {
    @Id
    val storeId: Long

    val storeName: String

    val storeCity: String?
}
