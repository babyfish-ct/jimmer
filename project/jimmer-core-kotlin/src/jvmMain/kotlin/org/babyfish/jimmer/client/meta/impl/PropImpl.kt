package org.babyfish.jimmer.client.meta.impl

import org.babyfish.jimmer.client.meta.Doc
import org.babyfish.jimmer.client.meta.Prop
import org.babyfish.jimmer.client.meta.TypeRef
import java.util.Properties

open class PropImpl<S>(
    source: S?,
    override var name: String
) : AstNode<S>(source), Prop {

    private var _type: TypeRefImpl<S>? = null

    override var doc: Doc? = null

    override val type: TypeRef
        get() = _type!!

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

    override fun toString(): String = "PropImpl{name='$name', doc=$doc, type=$_type}"

    open fun loadExportDoc(declaringQualifiedName: String, properties: Properties) {
        if (doc == null) {
            val docString = properties.getProperty(declaringQualifiedName + '.' + name)
            if (docString != null) {
                doc = Doc.parse(docString)
            }
        }
    }
}
