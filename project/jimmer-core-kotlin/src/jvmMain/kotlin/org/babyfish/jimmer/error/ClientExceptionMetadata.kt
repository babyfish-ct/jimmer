package org.babyfish.jimmer.error

import org.babyfish.jimmer.ClientException
import org.babyfish.jimmer.client.ApiIgnore
import org.babyfish.jimmer.impl.util.ClassCache
import org.babyfish.jimmer.impl.util.StringUtil
import org.babyfish.jimmer.json.JsonIgnore
import org.babyfish.jimmer.meta.ModelException
import java.lang.reflect.Method
import java.lang.reflect.Modifier
import java.util.Collections
import java.util.LinkedHashMap
import java.util.LinkedHashSet

class ClientExceptionMetadata private constructor(
    private val exceptionType: Class<*>,
    val family: String,
    val code: String?,
    val superMetadata: ClientExceptionMetadata?
) {

    private val rootMetadata: ClientExceptionMetadata =
        superMetadata?.rootMetadata ?: this

    val declaredGetterMap: Map<String, Method>

    val getterMap: Map<String, Method>

    @Volatile
    private var subMetadatas0: List<ClientExceptionMetadata>? = null

    val subMetadatas: List<ClientExceptionMetadata>?
        get() = subMetadatas0

    init {
        val declaredGetterMap = LinkedHashMap<String, Method>()
        for (method in exceptionType.declaredMethods) {
            if (Modifier.isStatic(method.modifiers) ||
                !Modifier.isPublic(method.modifiers) ||
                method.parameterTypes.isNotEmpty() ||
                method.typeParameters.isNotEmpty() ||
                method.returnType == Void.TYPE ||
                method.exceptionTypes.isNotEmpty() ||
                method.name == "getFamily" ||
                method.name == "getCode" ||
                (method.isAnnotationPresent(JsonIgnore::class.java) &&
                    method.getAnnotation(JsonIgnore::class.java).value) ||
                method.isAnnotationPresent(ApiIgnore::class.java)
            ) {
                continue
            }
            val propName = StringUtil.propName(
                method.name,
                method.returnType == Boolean::class.javaPrimitiveType
            ) ?: continue
            method.isAccessible = true
            declaredGetterMap[propName] = method
        }
        this.declaredGetterMap = Collections.unmodifiableMap(declaredGetterMap)
        this.getterMap = if (superMetadata == null) {
            this.declaredGetterMap
        } else {
            val getterMap = LinkedHashMap<String, Method>(
                ((superMetadata.declaredGetterMap.size + declaredGetterMap.size) * 4 + 2) / 3
            )
            getterMap.putAll(superMetadata.declaredGetterMap)
            getterMap.putAll(declaredGetterMap)
            Collections.unmodifiableMap(getterMap)
        }
    }

    private fun init() {
        if (subMetadatas0 != null) {
            return
        }
        val ce = exceptionType.getAnnotation(ClientException::class.java)!!
        val subTypes = ce.subTypes
        val metadataSet = LinkedHashSet<ClientExceptionMetadata>((subTypes.size * 4 + 2) / 3)
        for (subType in subTypes) {
            val subTypeClass = subType.java
            if (subTypeClass.superclass != exceptionType) {
                throw ModelException(
                    "Illegal type \"${exceptionType.name}\", " +
                        "it is decorated by \"@${ClientException::class.java.name}\" which specifies the sub type " +
                        "\"${subTypeClass.name}\", but the super type of that sub type is not current type"
                )
            }
            if (subTypeClass.getAnnotation(ClientException::class.java) == null) {
                throw ModelException(
                    "Illegal type \"${exceptionType.name}\", " +
                        "it is decorated by \"@${ClientException::class.java.name}\" which specifies the sub type " +
                        "\"${subTypeClass.name}\", but that sub type is not decorated by \"@${ClientException::class.java.name}\""
                )
            }
            val subMetadata = CACHE.get(subTypeClass)
            subMetadata.init()
            metadataSet.add(subMetadata)
        }
        subMetadatas0 = Collections.unmodifiableList(ArrayList(metadataSet))
    }

    companion object {

        private val CACHE: ClassCache<ClientExceptionMetadata> =
            ClassCache { create(it) }

        @JvmStatic
        fun of(exceptionType: Class<*>): ClientExceptionMetadata {
            val metadata = CACHE.get(exceptionType)
            metadata.init()
            return metadata
        }

        private fun create(type: Class<*>): ClientExceptionMetadata {
            if (!CodeBasedException::class.java.isAssignableFrom(type) &&
                !CodeBasedRuntimeException::class.java.isAssignableFrom(type)
            ) {
                throw IllegalArgumentException(
                    "Illegal type \"${type.name}\" extends neither " +
                        "\"${CodeBasedException::class.java.name}\" nor " +
                        "\"${CodeBasedRuntimeException::class.java.name}\""
                )
            }
            val ce = type.getAnnotation(ClientException::class.java)
                ?: throw ModelException(
                    "Illegal type \"${type.name}\", the exception type extends " +
                        "\"${CodeBasedException::class.java.name}\" or " +
                        "\"${CodeBasedRuntimeException::class.java.name}\" must be decorated by " +
                        "\"@${ClientException::class.java.name}\""
                )
            val code = ce.code
            val subTypes = ce.subTypes
            if (code.isEmpty() && subTypes.isEmpty()) {
                throw ModelException(
                    "Illegal type \"${type.name}\", it is decorated by " +
                        "@\"${ClientException::class.java.name}\" but neither \"code\" nor \"subTypes\" " +
                        "of the annotation is specified"
                )
            }
            if (code.isNotEmpty() && subTypes.isNotEmpty()) {
                throw ModelException(
                    "Illegal type \"${type.name}\", it is decorated by " +
                        "@\"${ClientException::class.java.name}\" but both \"code\" and \"subTypes\" " +
                        "of the annotation are specified"
                )
            }
            if (code.isNotEmpty() && Modifier.isAbstract(type.modifiers)) {
                throw ModelException(
                    "Illegal type \"${type.name}\", it is decorated by " +
                        "@\"${ClientException::class.java.name}\" and the \"code\" of the annotation is specified " +
                        "so that it cannot be abstract"
                )
            }
            if (subTypes.isNotEmpty() && !Modifier.isAbstract(type.modifiers)) {
                throw ModelException(
                    "Illegal type \"${type.name}\", it is decorated by " +
                        "@\"${ClientException::class.java.name}\" and the \"subTypes\" of the annotation is specified " +
                        "so that it must be abstract"
                )
            }

            val superType = type.superclass
            var superMetadata: ClientExceptionMetadata? = null
            if (superType != CodeBasedException::class.java &&
                superType != CodeBasedRuntimeException::class.java
            ) {
                val sce = superType.getAnnotation(ClientException::class.java)
                if (sce != null) {
                    if (sce.subTypes.none { it.java == type }) {
                        throw ModelException(
                            "Illegal type \"${type.name}\", its super type \"${superType.name}\" " +
                                "is decorated by ${ClientException::class.java.name}\" but the \"subTypes\" " +
                                "of the annotation does not contain current type"
                        )
                    }
                    superMetadata = CACHE.get(superType)
                }
            }

            var family = ce.family
            val superFamily = superMetadata?.family
            if (family.isEmpty()) {
                family = superFamily ?: "DEFAULT"
            } else if (superFamily != null && superFamily != family) {
                throw ModelException(
                    "Illegal type \"${type.name}\", its family is \"$family\" " +
                        "but the family of super exception is \"$superFamily\""
                )
            }
            return ClientExceptionMetadata(
                type,
                family,
                code.ifEmpty { null },
                superMetadata
            )
        }
    }
}
