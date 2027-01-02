package org.babyfish.jimmer.sql.ast.mutation

import org.babyfish.jimmer.meta.ImmutableProp
import org.babyfish.jimmer.meta.ImmutableType
import org.babyfish.jimmer.meta.TypedProp
import org.babyfish.jimmer.sql.compat.PlatformClass
import java.util.Objects

actual interface AffectedTable {

    class Entity(rawType: ImmutableType?) : AffectedTable {

        val type: ImmutableType = Objects.requireNonNull(rawType, "type cannot be null")!!

        override fun hashCode(): Int = type.hashCode()

        override fun equals(other: Any?): Boolean {
            if (this === other) return true
            if (other == null || javaClass != other.javaClass) return false
            val entity = other as Entity
            return type == entity.type
        }

        override fun toString(): String = "TableOf($type)"
    }

    class Middle(rawProp: ImmutableProp?) : AffectedTable {

        val prop: ImmutableProp = run {
            val p = Objects.requireNonNull(rawProp, "prop cannot be null")!!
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
            if (other == null || javaClass != other.javaClass) return false
            val middle = other as Middle
            return prop == middle.prop
        }

        override fun toString(): String = "Middle table of($prop)"
    }

    actual companion object {

        @JvmStatic
        actual fun of(type: Any): AffectedTable {
            return when (type) {
                is ImmutableType -> {
                    if (type.immutableAnnotation !is org.babyfish.jimmer.sql.Entity) {
                        throw IllegalArgumentException(
                            "\"$type\" is not entity"
                        )
                    }
                    Entity(type)
                }
                is Class<*> -> of(ImmutableType.get(type))
                is TypedProp<*, *> -> Middle(type.unwrap())
                is ImmutableProp -> Middle(type)
                else -> throw IllegalArgumentException("Unsupported affected table type: $type")
            }
        }
    }
}
