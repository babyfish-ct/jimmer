package org.babyfish.jimmer.sql.kt.sqlite

import org.babyfish.jimmer.sql.Entity
import org.babyfish.jimmer.sql.Id
import org.babyfish.jimmer.sql.Key
import org.babyfish.jimmer.sql.IdView
import org.babyfish.jimmer.sql.LogicalDeleted
import org.babyfish.jimmer.sql.ManyToOne
import org.babyfish.jimmer.sql.Table

@Entity
@Table(name = "EMPLOYEE")
interface Employee {
    @Id
    val id: Long
    @Key
    val name: String
    val gender: Gender
    @ManyToOne
    val department: Department?
    @IdView
    val departmentId: Long?
    @LogicalDeleted
    val deletedMillis: Long
}
