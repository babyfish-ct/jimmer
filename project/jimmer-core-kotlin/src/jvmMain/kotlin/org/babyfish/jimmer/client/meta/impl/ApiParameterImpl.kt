package org.babyfish.jimmer.client.meta.impl

import org.babyfish.jimmer.client.meta.ApiParameter
import org.babyfish.jimmer.client.meta.TypeRef

open class ApiParameterImpl<S>(
    source: S?,
    override val name: String
) : AstNode<S>(source), ApiParameter {

    private var _type: TypeRefImpl<S>? = null

    override var originalIndex: Int = 0

    override val type: TypeRef?
        get() = _type

    open fun setType(type: TypeRefImpl<S>) {
        this._type = type
    }

    override fun accept(visitor: AstNodeVisitor<S>) {
        try {
            if (!visitor.visitAstNode(this)) {
                return
            }
            _type!!.accept(visitor)
        } finally {
            visitor.visitedAstNode(this)
        }
    }

    override fun toString(): String = "ParameterImpl{name='$name', type=$_type}"
}
