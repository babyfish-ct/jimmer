package org.babyfish.jimmer.client.meta.impl

import org.babyfish.jimmer.client.meta.ApiOperation
import org.babyfish.jimmer.client.meta.ApiParameter
import org.babyfish.jimmer.client.meta.Doc
import org.babyfish.jimmer.client.meta.TypeName
import org.babyfish.jimmer.client.meta.TypeRef
import java.util.ArrayList
import java.util.Collections

open class ApiOperationImpl<S>(
    source: S?,
    override var name: String
) : AstNode<S>(source), ApiOperation {

    private var _groups: List<String>? = null

    private val _parameters: ArrayList<ApiParameterImpl<S>> = ArrayList()

    private var _returnType: TypeRefImpl<S>? = null

    private var _exceptionTypes: List<TypeRefImpl<S>> = emptyList()

    private var keyBuilder: StringBuilder? = null

    private var cachedKey: String? = null

    override var groups: List<String>?
        get() = _groups
        set(value) {
            _groups = if (value == null || value.isEmpty()) {
                null
            } else {
                Collections.unmodifiableList(value as MutableList<String>)
            }
        }

    override val parameters: List<ApiParameter>
        get() = _parameters

    override val returnType: TypeRef?
        get() = _returnType

    override val exceptionTypes: List<TypeRef>
        get() = _exceptionTypes

    override var doc: Doc? = null

    open fun addParameter(parameter: ApiParameterImpl<S>) {
        _parameters.add(parameter)
        addIgnoredParameter(parameter)
    }

    open fun addIgnoredParameter(parameter: ApiParameterImpl<S>) {
        var builder = keyBuilder
        if (builder == null) {
            builder = StringBuilder(name)
            keyBuilder = builder
        }
        val type = parameter.type
        if (type == null) {
            builder.append(':')
            return // issue #887
        }
        var typeName = type.typeName
        if (typeName.typeVariable != null) {
            throw AssertionError(
                "Illegal parameter \"${parameter.name}\", its type cannot be type variable"
            )
        }
        if (typeName.isPrimitive && type.isNullable) {
            typeName = typeName.box()
        }
        builder.append(':').append(typeName)
    }

    open fun setReturnType(returnType: TypeRefImpl<S>?) {
        this._returnType = returnType
    }

    open fun setExceptionTypeNames(exceptionTypeNames: Collection<@JvmSuppressWildcards TypeName>) {
        val typeRefs = ArrayList<TypeRefImpl<S>>(exceptionTypeNames.size)
        for (exceptionTypeName in exceptionTypeNames) {
            val typeRef = TypeRefImpl<S>()
            typeRef.typeName = exceptionTypeName
            typeRefs.add(typeRef)
        }
        _exceptionTypes = Collections.unmodifiableList(typeRefs)
    }

    override fun accept(visitor: AstNodeVisitor<S>) {
        try {
            if (!visitor.visitAstNode(this)) {
                return
            }
            for (parameter in _parameters) {
                parameter.accept(visitor)
            }
            _returnType?.accept(visitor)
            for (typeRef in _exceptionTypes) {
                typeRef.accept(visitor)
            }
        } finally {
            visitor.visitedAstNode(this)
        }
    }

    override fun toString(): String =
        key().replaceFirst(":", "(").replace(":", ", ") + ')'

    open fun key(): String {
        var cached = cachedKey
        if (cached == null) {
            val builder = keyBuilder
            cached = if (builder == null) {
                name
            } else {
                keyBuilder = null
                builder.toString()
            }
            cachedKey = cached
        }
        return cached
    }

    open fun setKey(key: String?) {
        this.cachedKey = key
        this.keyBuilder = null
    }
}
