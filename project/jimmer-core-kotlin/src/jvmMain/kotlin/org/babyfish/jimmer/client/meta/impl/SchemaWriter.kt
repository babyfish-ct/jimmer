package org.babyfish.jimmer.client.meta.impl

import org.babyfish.jimmer.client.meta.ApiOperation
import org.babyfish.jimmer.client.meta.ApiParameter
import org.babyfish.jimmer.client.meta.ApiService
import org.babyfish.jimmer.client.meta.Doc
import org.babyfish.jimmer.client.meta.EnumConstant
import org.babyfish.jimmer.client.meta.Prop
import org.babyfish.jimmer.client.meta.Schema
import org.babyfish.jimmer.client.meta.TypeDefinition
import org.babyfish.jimmer.client.meta.TypeRef
import java.util.ArrayList
import java.util.LinkedHashMap

internal object SchemaWriter {

    fun schema(schema: Schema): Map<String, Any?> {
        val json = LinkedHashMap<String, Any?>()
        json["services"] = array(schema.apiServiceMap.values) { service(it) }
        json["definitions"] = array(schema.typeDefinitionMap.values) { definition(it) }
        return json
    }

    private fun service(service: ApiService): Map<String, Any?> {
        val json = LinkedHashMap<String, Any?>()
        json["typeName"] = service.typeName.toString(true)
        addGroups(json, service.groups)
        addDoc(json, service.doc)
        addArray(json, "operations", service.operations) { operation(it) }
        return json
    }

    private fun operation(operation: ApiOperation): Map<String, Any?> {
        val json = LinkedHashMap<String, Any?>()
        json["name"] = operation.name
        json["key"] = (operation as ApiOperationImpl<*>).key()
        addGroups(json, operation.groups)
        addDoc(json, operation.doc)
        addArray(json, "parameters", operation.parameters) { parameter(it) }
        val returnType = operation.returnType
        if (returnType != null) {
            json["returnType"] = typeRef(returnType)
        }
        addArray(json, "exceptions", operation.exceptionTypes) { ref -> ref.typeName.toString(true) }
        return json
    }

    private fun parameter(parameter: ApiParameter): Map<String, Any?> {
        val json = LinkedHashMap<String, Any?>()
        json["name"] = parameter.name
        json["type"] = typeRef(parameter.type!!)
        json["index"] = parameter.originalIndex
        return json
    }

    private fun definition(definition: TypeDefinition): Map<String, Any?> {
        val json = LinkedHashMap<String, Any?>()
        json["typeName"] = definition.typeName.toString(true)
        if (definition.kind != TypeDefinition.Kind.OBJECT) {
            json["kind"] = definition.kind.name
        }
        addDoc(json, definition.doc)
        val error = definition.error
        if (error != null) {
            val details = LinkedHashMap<String, Any?>()
            details["family"] = error.family
            details["code"] = error.code
            json["error"] = details
        }
        if (definition.isApiIgnore) {
            json["apiIgnore"] = true
        }
        addGroups(json, definition.groups)
        addArray(json, "props", definition.propMap.values) { prop(it) }
        addArray(json, "superTypes", definition.superTypes) { typeRef(it) }
        addArray(json, "branches", definition.polymorphicBranches) { typeRef(it) }
        addArray(json, "constants", definition.enumConstantMap.values) { constant(it) }
        return json
    }

    private fun prop(prop: Prop): Map<String, Any?> {
        val json = LinkedHashMap<String, Any?>()
        json["name"] = prop.name
        json["type"] = typeRef(prop.type)
        addDoc(json, prop.doc)
        return json
    }

    private fun constant(constant: EnumConstant): Map<String, Any?> {
        val json = LinkedHashMap<String, Any?>()
        json["name"] = constant.name
        addDoc(json, constant.doc)
        return json
    }

    private fun typeRef(ref: TypeRef): Map<String, Any?> {
        val json = LinkedHashMap<String, Any?>()
        json["typeName"] = ref.typeName.toString(true)
        if (ref.isNullable) {
            json["nullable"] = true
        }
        addArray(json, "arguments", ref.arguments) { typeRef(it) }
        if (ref.fetchBy != null) {
            json["fetchBy"] = ref.fetchBy
            json["fetcherOwner"] = ref.fetcherOwner!!.toString()
            json["fetcherDoc"] = ref.fetcherDoc?.let { toDoc(it) }
        }
        return json
    }

    private fun addDoc(json: MutableMap<String, Any?>, doc: Doc?) {
        if (doc != null) {
            json["doc"] = toDoc(doc)
        }
    }

    private fun toDoc(doc: Doc): Map<String, Any?> {
        val json = LinkedHashMap<String, Any?>()
        if (doc.value != null) {
            json["value"] = doc.value
        }
        if (doc.parameterValueMap.isNotEmpty()) {
            json["parameters"] = doc.parameterValueMap
        }
        if (doc.returnValue != null) {
            json["return"] = doc.returnValue
        }
        if (doc.propertyValueMap.isNotEmpty()) {
            json["properties"] = doc.propertyValueMap
        }
        return json
    }

    private fun addGroups(json: MutableMap<String, Any?>, groups: Collection<String>?) {
        if (groups != null) {
            json["groups"] = ArrayList(groups)
        }
    }

    private fun <T> addArray(
        json: MutableMap<String, Any?>,
        name: String,
        values: Collection<T>,
        mapper: (T) -> Any?
    ) {
        if (values.isNotEmpty()) {
            json[name] = array(values, mapper)
        }
    }

    private fun <T> array(values: Collection<T>, mapper: (T) -> Any?): List<Any?> {
        val json = ArrayList<Any?>(values.size)
        for (value in values) {
            json.add(mapper(value))
        }
        return json
    }
}
