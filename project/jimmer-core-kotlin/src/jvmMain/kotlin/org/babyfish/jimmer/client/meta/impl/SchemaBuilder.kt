package org.babyfish.jimmer.client.meta.impl

import org.babyfish.jimmer.client.meta.Schema
import org.babyfish.jimmer.client.meta.TypeName
import java.security.Principal
import java.util.LinkedList
import java.util.TreeMap
import java.util.function.Consumer

@Suppress("UNCHECKED_CAST")
abstract class SchemaBuilder<S>(original: Schema?) {

    private val stack: LinkedList<AstNode<S>> = LinkedList()

    init {
        var serviceMap: MutableMap<TypeName, ApiServiceImpl<S>>? = null
        if (original != null) {
            val rawMap = original.apiServiceMap as Map<TypeName, ApiServiceImpl<S>>
            val sorted = TreeMap<TypeName, ApiServiceImpl<S>>(rawMap)
            val iterator = sorted.keys.iterator()
            while (iterator.hasNext()) {
                if (loadSource(iterator.next().toString()) == null) {
                    iterator.remove()
                }
            }
            serviceMap = sorted
        }
        val schema = SchemaImpl<S>(serviceMap)
        stack.push(schema)
    }

    @Suppress("UNCHECKED_CAST")
    open fun <X : AstNode<S>> ancestor(type: Class<*>): X? {
        for (node in stack) {
            if (node.javaClass == type) {
                return node as X
            }
        }
        return null
    }

    fun ancestorSource(vararg types: Class<*>): S {
        for (node in stack) {
            val source = node.source
            if (source != null) {
                if (types.isEmpty()) {
                    return source
                }
                for (otherType in types) {
                    if (node.javaClass == otherType) {
                        return source
                    }
                }
            }
        }
        val noSource: Any? = null
        return noSource as S
    }

    @Suppress("UNCHECKED_CAST")
    open fun <X : AstNode<S>> current(): X = stack.peek() as X

    open fun <X : AstNode<*>> parent(parentType: Class<X>): X? {
        if (stack.size < 2) {
            return null
        }
        val parent = stack[1]
        return if (parentType.isAssignableFrom(parent.javaClass)) {
            parentType.cast(parent)
        } else {
            null
        }
    }

    open fun api(source: S?, typeName: TypeName, block: Consumer<ApiServiceImpl<S>>) {
        run(ApiServiceImpl(source, typeName), block)
    }

    open fun operation(source: S?, name: String, block: Consumer<ApiOperationImpl<S>>) {
        run(ApiOperationImpl(source, name), block)
    }

    open fun parameter(source: S?, name: String, block: Consumer<ApiParameterImpl<S>>) {
        run(ApiParameterImpl(source, name), block)
    }

    open fun typeRef(block: Consumer<TypeRefImpl<S>>) {
        run(TypeRefImpl<S>(), block)
    }

    open fun definition(source: S?, typeName: TypeName, block: Consumer<TypeDefinitionImpl<S>>) {
        run(TypeDefinitionImpl(source, typeName), block)
    }

    open fun prop(source: S?, name: String, block: Consumer<PropImpl<S>>) {
        run(PropImpl(source, name), block)
    }

    open fun constant(source: S?, name: String, block: Consumer<EnumConstantImpl<S>>) {
        run(EnumConstantImpl(source, name), block)
    }

    private fun <X : AstNode<S>> run(child: X, block: Consumer<X>) {
        stack.push(child)
        try {
            block.accept(child)
        } finally {
            stack.pop()
        }
    }

    open fun push(child: AstNode<S>) {
        stack.push(child)
    }

    open fun pop() {
        stack.pop()
    }

    open fun build(): Schema {
        resolve()
        unnecessaryPart()
        return stack.peek() as Schema
    }

    protected abstract fun loadSource(typeName: String): S?

    protected abstract fun throwException(source: S, message: String)

    protected abstract fun fillDefinition(source: S?)

    @JvmSynthetic
    internal fun resolveLoadSource(typeName: String): S? = loadSource(typeName)

    @JvmSynthetic
    internal fun resolveThrowException(source: S, message: String) = throwException(source, message)

    @JvmSynthetic
    internal fun resolveFillDefinition(source: S?) = fillDefinition(source)

    private fun resolve() {
        val schema: SchemaImpl<S> = current()
        schema.accept(TypeDefinitionVisitor(this))
    }

    @Suppress("UNCHECKED_CAST")
    private fun unnecessaryPart() {
        val schema: SchemaImpl<S> = current()
        for (service in schema.apiServiceMap.values) {
            for (operation in service.operations) {
                val parameters = operation.parameters as MutableList<ApiParameterImpl<S>>
                parameters.removeAll { parameter ->
                    val typeName = parameter.type!!.typeName
                    if (IGNORED_PARAMETER_TYPES.contains(typeName.toString())) {
                        true
                    } else {
                        val typeDefinition = schema.typeDefinitionMap[typeName]
                        typeDefinition != null && typeDefinition.isApiIgnore
                    }
                }
            }
        }
    }

    companion object {

        private val IGNORED_PARAMETER_TYPES: Set<String> = hashSetOf(
            "javax.servlet.http.HttpServletRequest",
            "javax.servlet.http.ServletRequest",
            "javax.servlet.http.HttpServletResponse",
            "javax.servlet.http.ServletResponse",
            "jakarta.servlet.http.HttpServletRequest",
            "jakarta.servlet.http.ServletRequest",
            "jakarta.servlet.http.HttpServletResponse",
            "jakarta.servlet.http.ServletResponse",
            Principal::class.java.name
        )
    }
}
