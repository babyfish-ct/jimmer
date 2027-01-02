package org.babyfish.jimmer.client.meta.impl

import org.babyfish.jimmer.client.meta.Doc
import org.babyfish.jimmer.client.meta.TypeName
import org.babyfish.jimmer.client.meta.TypeRef
import java.util.ArrayList

open class TypeRefImpl<S> : AstNode<S>, TypeRef {

    constructor() : super(null)

    private var _typeName: TypeName? = null

    private var nullable: Boolean = false

    private val _arguments: ArrayList<TypeRefImpl<S>> = ArrayList()

    override var typeName: TypeName
        get() = _typeName!!
        set(value) {
            _typeName = value
        }

    override var isNullable: Boolean
        get() = nullable
        set(value) {
            nullable = value
        }

    override val arguments: List<TypeRef>
        get() = _arguments

    override var fetchBy: String? = null

    private var fetchOwner: TypeName? = null

    override var fetcherOwner: TypeName?
        get() = fetchOwner
        set(value) {
            fetchOwner = value
        }

    override var fetcherDoc: Doc? = null

    open fun addArgument(argument: TypeRefImpl<S>) {
        _arguments.add(argument)
    }

    open fun replaceBy(typeRef: TypeRefImpl<S>, isNullable: Boolean?) {
        source = typeRef.source
        _typeName = typeRef._typeName
        nullable = isNullable ?: typeRef.nullable
        fetchBy = typeRef.fetchBy
        fetchOwner = typeRef.fetchOwner
        fetcherDoc = typeRef.fetcherDoc
    }

    override fun accept(visitor: AstNodeVisitor<S>) {
        try {
            if (!visitor.visitAstNode(this)) {
                return
            }
            for (argument in _arguments) {
                argument.accept(visitor)
            }
        } finally {
            visitor.visitedAstNode(this)
        }
    }

    override fun equals(other: Any?): Boolean {
        if (this === other) return true
        if (other == null || javaClass != other.javaClass) return false

        val typeRef = other as TypeRefImpl<*>

        if (nullable != typeRef.nullable) return false
        if (typeName != typeRef.typeName) return false
        if (arguments != typeRef.arguments) return false
        if (fetchBy != typeRef.fetchBy) return false
        return fetchOwner == typeRef.fetchOwner
    }

    override fun hashCode(): Int {
        var result = typeName.hashCode()
        result = 31 * result + if (nullable) 1 else 0
        result = 31 * result + arguments.hashCode()
        result = 31 * result + (fetchBy?.hashCode() ?: 0)
        result = 31 * result + (fetchOwner?.hashCode() ?: 0)
        return result
    }

    override fun toString(): String =
        "TypeRefImpl{typeName='$_typeName', nullable=$nullable, arguments=$_arguments, " +
            "fetchBy='$fetchBy', fetchOwner='$fetchOwner'}"
}
