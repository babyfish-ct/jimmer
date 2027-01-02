package org.babyfish.jimmer.sql.kt.sqlite

import org.babyfish.jimmer.sql.Entity
import org.babyfish.jimmer.sql.Id
import org.babyfish.jimmer.sql.Key
import org.babyfish.jimmer.sql.LogicalDeleted
import org.babyfish.jimmer.sql.OneToMany
import org.babyfish.jimmer.sql.Table

@Entity
@Table(name = "DEPARTMENT")
interface Department {
    @Id
    val id: Long
    @Key
    val name: String
    @LogicalDeleted
    val deletedMillis: Long
    @OneToMany(mappedBy = "department")
    val employees: List<Employee>
}
