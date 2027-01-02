package org.babyfish.jimmer.client.meta

interface TypeDefinition {

    val typeName: TypeName

    val kind: Kind

    val isApiIgnore: Boolean

    val doc: Doc?

    val error: Error?

    val groups: List<String>?

    val propMap: Map<String, Prop>

    val superTypes: List<TypeRef>

    val polymorphicBranches: List<TypeRef>

    val enumConstantMap: Map<String, EnumConstant>

    enum class Kind {
        IMMUTABLE,
        OBJECT,
        ENUM
    }

    class Error(val family: String, val code: String) {

        override fun hashCode(): Int = 31 * family.hashCode() + code.hashCode()

        override fun equals(other: Any?): Boolean {
            if (this === other) return true
            if (other !is Error) return false
            return family == other.family && code == other.code
        }

        override fun toString(): String = "Error{family='$family', code='$code'}"
    }
}
