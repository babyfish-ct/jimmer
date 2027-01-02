package org.babyfish.jimmer.sql.kt.common.model.tree

import org.babyfish.jimmer.sql.Column
import org.babyfish.jimmer.sql.DissociateAction
import org.babyfish.jimmer.sql.Entity
import org.babyfish.jimmer.sql.Id
import org.babyfish.jimmer.sql.Key
import org.babyfish.jimmer.sql.ManyToOne
import org.babyfish.jimmer.sql.OneToMany
import org.babyfish.jimmer.sql.OnDissociate
import org.babyfish.jimmer.sql.OrderedProp
import org.babyfish.jimmer.sql.Table

@Entity
@Table(name = "COMMON_TREE_NODE")
interface TreeNode {

    @Key
    val name: String

    @ManyToOne
    @Key
    @OnDissociate(DissociateAction.DELETE)
    val parent: TreeNode?

    @OneToMany(mappedBy = "parent", orderedProps = [OrderedProp("id")])
    val childNodes: List<TreeNode>

    @Id
    @Column(name = "NODE_ID")
    val id: Long
}
