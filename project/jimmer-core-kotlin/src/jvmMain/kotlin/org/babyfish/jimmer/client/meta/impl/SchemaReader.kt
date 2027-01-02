package org.babyfish.jimmer.client.meta.impl

import org.babyfish.jimmer.client.meta.Doc
import org.babyfish.jimmer.client.meta.TypeDefinition
import org.babyfish.jimmer.client.meta.TypeName
import org.babyfish.jimmer.json.Node
import java.util.ArrayList
import java.util.Collections
import java.util.LinkedHashMap

internal class SchemaReader(private val groups: Set<String>?) {

    fun schema(json: Node, servicesOnly: Boolean): SchemaImpl<Any> {
        require(json, Node.Kind.OBJECT)
        val schema = SchemaImpl<Any>()
        forEachObjectArray(json.get("services")) { serviceNode ->
            val serviceGroups = parseGroups(serviceNode)
            if (isAllowed(serviceGroups)) {
                schema.addApiService(service(serviceNode, serviceGroups))
            }
        }
        if (!servicesOnly) {
            forEachObjectArray(json.get("definitions")) { definitionNode ->
                val definitionGroups = parseGroups(definitionNode)
                if (isAllowed(definitionGroups)) {
                    schema.addTypeDefinition(definition(definitionNode, definitionGroups))
                }
            }
        }
        return schema
    }

    private fun service(json: Node, serviceGroups: List<String>?): ApiServiceImpl<Any> {
        val service = ApiServiceImpl<Any>(null, typeName(json))
        service.groups = serviceGroups
        service.doc = doc(json.get("doc"))
        forEachObject(json, "operations") { node ->
            val groups = parseGroups(node)
            if (isAllowed(groups)) {
                service.addOperation(operation(node, groups))
            }
        }
        return service
    }

    private fun operation(json: Node, groups: List<String>?): ApiOperationImpl<Any> {
        val operation = ApiOperationImpl<Any>(null, string(json.get("name")))
        operation.setKey(string(json.get("key")))
        operation.groups = groups
        operation.doc = doc(json.get("doc"))
        forEachObject(json, "parameters") { node ->
            val parameter = ApiParameterImpl<Any>(null, string(node.get("name")))
            parameter.setType(typeRef(require(node.get("type"), Node.Kind.OBJECT)))
            parameter.originalIndex =
                Integer.parseInt(require(node.get("index"), Node.Kind.NUMBER).toJavaValue().toString())
            operation.addParameter(parameter)
        }
        if (json.get("returnType") != null) {
            operation.setReturnType(typeRef(require(json.get("returnType"), Node.Kind.OBJECT)))
        }
        val exceptions: Node? = json.get("exceptions")
        if (exceptions != null) {
            val typeNames = ArrayList<TypeName>()
            require(exceptions, Node.Kind.ARRAY)
            for (i in 0 until exceptions.size()) {
                typeNames.add(TypeName.parse(string(exceptions.get(i))))
            }
            operation.setExceptionTypeNames(typeNames)
        }
        return operation
    }

    private fun definition(json: Node, groups: List<String>?): TypeDefinitionImpl<Any> {
        val definition = TypeDefinitionImpl<Any>(null, typeName(json))
        definition.mergeGroups(groups)
        definition.kind = TypeDefinition.Kind.valueOf(string(json, "kind", "OBJECT")!!)
        definition.doc = doc(json.get("doc"))
        val error: Node? = json.get("error")
        if (error != null) {
            val node = require(error, Node.Kind.OBJECT)
            definition.error = TypeDefinition.Error(string(node.get("family")), string(node.get("code")))
        }
        definition.isApiIgnore = flag(json, "apiIgnore")
        forEachObject(json, "props") { node ->
            val prop = PropImpl<Any>(null, string(node.get("name")))
            prop.setType(typeRef(require(node.get("type"), Node.Kind.OBJECT)))
            prop.doc = doc(node.get("doc"))
            definition.addProp(prop)
        }
        forEachObject(json, "superTypes") { node -> definition.addSuperType(typeRef(node)) }
        forEachObject(json, "branches") { node -> definition.addPolymorphicBranch(typeRef(node)) }
        forEachObject(json, "constants") { node ->
            val constant = EnumConstantImpl<Any>(null, string(node.get("name")))
            constant.doc = doc(node.get("doc"))
            definition.addEnumConstant(constant)
        }
        return definition
    }

    private fun typeRef(json: Node): TypeRefImpl<Any> {
        val ref = TypeRefImpl<Any>()
        ref.typeName = typeName(json)
        ref.isNullable = flag(json, "nullable")
        forEachObject(json, "arguments") { node -> ref.addArgument(typeRef(node)) }
        if (json.get("fetchBy") != null) {
            ref.fetchBy = string(json.get("fetchBy"))
            ref.fetcherOwner = TypeName.parse(string(json.get("fetcherOwner")))
            ref.fetcherDoc = doc(json.get("fetcherDoc"))
        }
        return ref
    }

    private fun isAllowed(elementGroups: List<String>?): Boolean {
        return groups == null || groups.isEmpty() ||
            elementGroups == null || elementGroups.isEmpty() ||
            !Collections.disjoint(elementGroups!!, groups!!)
    }

    companion object {

        private fun typeName(json: Node): TypeName =
            TypeName.parse(string(json.get("typeName")))

        private fun doc(value: Node?): Doc? {
            if (value == null || value.isNull()) {
                return null
            }
            val json = require(value, Node.Kind.OBJECT)
            return Doc(
                string(json, "value", null),
                stringMap(json.get("parameters")),
                string(json, "return", null),
                stringMap(json.get("properties"))
            )
        }

        private fun stringMap(value: Node?): Map<String, String?> {
            if (value == null) {
                return emptyMap()
            }
            val map = LinkedHashMap<String, String?>()
            val iterator = require(value, Node.Kind.OBJECT).fieldsIterator()
            while (iterator.hasNext()) {
                val entry = iterator.next()
                val text = entry.value
                map[entry.key] = if (text.isNull()) null else string(text)
            }
            return map
        }

        private fun parseGroups(json: Node): List<String>? {
            val value: Node = json.get("groups") ?: return null
            val groups = ArrayList<String>()
            require(value, Node.Kind.ARRAY)
            for (i in 0 until value.size()) {
                groups.add(string(value.get(i)))
            }
            return groups
        }

        private fun forEachObject(json: Node, name: String, consumer: (Node) -> Unit) {
            val array: Node? = json.get(name)
            if (array != null) {
                forEachObjectArray(array, consumer)
            }
        }

        private fun forEachObjectArray(array: Node?, consumer: (Node) -> Unit) {
            val arrayNode = require(array, Node.Kind.ARRAY)
            for (i in 0 until arrayNode.size()) {
                consumer(require(arrayNode.get(i), Node.Kind.OBJECT))
            }
        }

        private fun require(value: Node?, kind: Node.Kind): Node {
            if (value == null || value.kind() != kind) {
                throw IllegalArgumentException("Expected a JSON $kind in client schema")
            }
            return value
        }

        private fun string(value: Node?): String =
            require(value, Node.Kind.STRING).toJavaValue() as String

        private fun string(obj: Node, name: String, defaultValue: String?): String? {
            val value: Node? = obj.get(name)
            return if (value != null) string(value) else defaultValue
        }

        private fun flag(obj: Node, name: String): Boolean {
            val value: Node? = obj.get(name)
            return value != null && require(value, Node.Kind.BOOLEAN).toJavaValue() as Boolean
        }
    }
}
