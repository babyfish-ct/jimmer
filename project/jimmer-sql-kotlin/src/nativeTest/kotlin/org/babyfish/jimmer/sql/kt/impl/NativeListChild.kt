package org.babyfish.jimmer.sql.kt.impl

import org.babyfish.jimmer.sql.Entity
import org.babyfish.jimmer.sql.Id
import org.babyfish.jimmer.sql.ManyToOne
import org.babyfish.jimmer.sql.Table

@Entity
@Table(name = "NATIVE_LIST_CHILD")
interface NativeListChild {
    @Id
    val id: Long
    val name: String
    @ManyToOne
    val parent: NativeListParent?
}
