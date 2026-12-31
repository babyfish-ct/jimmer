package org.babyfish.jimmer.sql.ast.mutation

import org.babyfish.jimmer.meta.ImmutableProp
import org.babyfish.jimmer.meta.ImmutableType
import org.babyfish.jimmer.meta.TypedProp
import org.babyfish.jimmer.sql.compat.PlatformClass
import org.babyfish.jimmer.sql.compat.immutableTypeOf

actual interface AffectedTable {

    class Entity(rawType: ImmutableType?) : AffectedTable {

        val type: ImmutableType = requireNotNull(rawType) { "type cannot be null" }

        override fun hashCode(): Int = type.hashCode()

        override fun equals(other: Any?): Boolean {
            if (this === other) return true
            if (other == null || this::class != other::class) return false
            return type == (other as Entity).type
        }

        override fun toString(): String = "TableOf($type)"
    }

    class Middle(rawProp: ImmutableProp?) : AffectedTable {

        val prop: ImmutableProp = run {
            val p = requireNotNull(rawProp) { "prop cannot be null" }
            val storageProp = p.mappedBy ?: p
            if (!storageProp.isMiddleTableDefinition) {
                throw IllegalArgumentException(
                    "\"$p\" is neither middle table property nor inverse property of middle table property"
                )
            }
            storageProp
        }

        override fun hashCode(): Int = prop.hashCode()

        override fun equals(other: Any?): Boolean {
            if (this === other) return true
            if (other == null || this::class != other::class) return false
            return prop == (other as Middle).prop
        }

        override fun toString(): String = "Middle table of($prop)"
    }

    actual companion object {
        actual fun of(type: Any): AffectedTable =
            when (type) {
                is ImmutableType -> {
                    if (!type.isEntity) {
                        throw IllegalArgumentException("\"$type\" is not entity")
                    }
                    Entity(type)
                }
                is PlatformClass<*> -> of(immutableTypeOf(type))
                is TypedProp<*, *> -> Middle(type.unwrap())
                is ImmutableProp -> Middle(type)
                else -> throw IllegalArgumentException("Unsupported affected table type: $type")
            }
    }
}
