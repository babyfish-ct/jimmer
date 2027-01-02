package org.babyfish.jimmer.client.meta.impl

import org.babyfish.jimmer.client.ApiIgnore
import org.babyfish.jimmer.client.meta.ApiOperation
import org.babyfish.jimmer.client.meta.ApiService
import org.babyfish.jimmer.client.meta.Doc
import org.babyfish.jimmer.client.meta.TypeName
import java.lang.reflect.Parameter
import java.util.ArrayList
import java.util.Collection
import java.util.Collections

open class ApiServiceImpl<S>(
    source: S?,
    override val typeName: TypeName
) : AstNode<S>(source), ApiService {

    private var _groups: List<String>? = null

    private val _operations: ArrayList<ApiOperationImpl<S>> = ArrayList()

    override var groups: List<String>?
        get() = _groups
        set(value) {
            _groups = if (value == null || value.isEmpty()) {
                null
            } else {
                Collections.unmodifiableList(value as MutableList<String>)
            }
        }

    override var doc: Doc? = null

    override val operations: List<ApiOperation>
        get() = _operations

    override fun findOperation(name: String, vararg parameters: Parameter): ApiOperation? {
        val keyBuilder = StringBuilder(name)
        for (parameter in parameters) {
            keyBuilder.append(':')
            if (parameter.isAnnotationPresent(ApiIgnore::class.java)) {
                continue
            }
            val type = parameter.type
            when {
                type.isArray -> keyBuilder.append(List::class.java.name)
                Collection::class.java.isAssignableFrom(type) -> keyBuilder.append(List::class.java.name)
                else -> keyBuilder.append(fullName(type))
            }
        }
        val key = keyBuilder.toString()
        for (operation in _operations) {
            if (operation.key() == key) {
                return operation
            }
        }
        return null
    }

    open fun addOperation(operation: ApiOperationImpl<S>) {
        _operations.add(operation)
    }

    override fun accept(visitor: AstNodeVisitor<S>) {
        try {
            if (!visitor.visitAstNode(this)) {
                return
            }
            for (operation in _operations) {
                operation.accept(visitor)
            }
        } finally {
            visitor.visitedAstNode(this)
        }
    }

    override fun toString(): String = typeName.toString()

    open fun value(): String = "<api>"

    companion object {

        private fun fullName(type: Class<*>): String {
            val declaringClass = type.declaringClass
            return if (declaringClass != null) {
                fullName(declaringClass) + '.' + type.simpleName
            } else {
                type.name
            }
        }
    }
}
