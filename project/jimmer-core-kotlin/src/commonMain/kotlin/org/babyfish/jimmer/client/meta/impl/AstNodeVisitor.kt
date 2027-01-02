package org.babyfish.jimmer.client.meta.impl

interface AstNodeVisitor<S> {

    fun visitAstNode(astNode: AstNode<S>): Boolean

    fun visitedAstNode(astNode: AstNode<S>) {}
}
