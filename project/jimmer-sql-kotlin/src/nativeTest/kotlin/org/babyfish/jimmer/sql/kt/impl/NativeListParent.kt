package org.babyfish.jimmer.sql.kt.impl

import org.babyfish.jimmer.sql.Entity
import org.babyfish.jimmer.sql.Id
import org.babyfish.jimmer.sql.OneToMany
import org.babyfish.jimmer.sql.Table

@Entity
@Table(name = "NATIVE_LIST_PARENT")
interface NativeListParent {
    @Id
    val id: Long
    val name: String
    @OneToMany(mappedBy = "parent")
    val children: List<NativeListChild>
}
