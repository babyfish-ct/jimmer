package org.babyfish.jimmer.sql.kt.sqlite

import org.babyfish.jimmer.sql.Column
import org.babyfish.jimmer.sql.DissociateAction
import org.babyfish.jimmer.sql.Entity
import org.babyfish.jimmer.sql.Id
import org.babyfish.jimmer.sql.Key
import org.babyfish.jimmer.sql.ManyToOne
import org.babyfish.jimmer.sql.OneToMany
import org.babyfish.jimmer.sql.OnDissociate
import org.babyfish.jimmer.sql.Table

@Entity
@Table(name = "TREE_NODE")
interface TreeNode {
    @Id
    @Column(name = "NODE_ID")
    val id: Long
    @Key
    val name: String
    @Key
    @ManyToOne
    @OnDissociate(DissociateAction.DELETE)
    val parent: TreeNode?
    @OneToMany(mappedBy = "parent")
    val childNodes: List<TreeNode>
}
