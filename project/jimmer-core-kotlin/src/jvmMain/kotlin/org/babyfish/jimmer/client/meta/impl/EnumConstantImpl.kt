package org.babyfish.jimmer.client.meta.impl

import org.babyfish.jimmer.client.meta.Doc
import org.babyfish.jimmer.client.meta.EnumConstant

open class EnumConstantImpl<S>(
    source: S?,
    override val name: String
) : AstNode<S>(source), EnumConstant {

    override var doc: Doc? = null

    override fun accept(visitor: AstNodeVisitor<S>) {
        visitor.visitAstNode(this)
        visitor.visitedAstNode(this)
    }
}
