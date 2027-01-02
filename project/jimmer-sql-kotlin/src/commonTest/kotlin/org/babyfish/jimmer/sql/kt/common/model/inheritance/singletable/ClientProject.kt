package org.babyfish.jimmer.sql.kt.common.model.inheritance.singletable

import org.babyfish.jimmer.sql.Entity
import org.babyfish.jimmer.sql.GeneratedValue
import org.babyfish.jimmer.sql.GenerationType
import org.babyfish.jimmer.sql.Id
import org.babyfish.jimmer.sql.JoinTable
import org.babyfish.jimmer.sql.ManyToMany
import org.babyfish.jimmer.sql.ManyToOne
import org.babyfish.jimmer.sql.Table

@Entity
@Table(name = "COMMON_SINGLE_CLIENT_PROJECT")
interface ClientProject {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    val id: Long

    val name: String

    @ManyToOne
    val client: Client?

    @ManyToMany
    @JoinTable(
        name = "COMMON_SINGLE_CLIENT_PROJECT_PARTICIPANT_MAPPING",
        joinColumnName = "PROJECT_ID",
        inverseJoinColumnName = "CLIENT_ID",
        readonly = true,
        cascadeDeletedByTarget = true
    )
    val participants: List<Client>
}
