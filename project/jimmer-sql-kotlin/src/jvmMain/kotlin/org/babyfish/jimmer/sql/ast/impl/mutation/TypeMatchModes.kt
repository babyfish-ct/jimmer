package org.babyfish.jimmer.sql.ast.impl.mutation

import org.babyfish.jimmer.meta.ImmutableType
import org.babyfish.jimmer.sql.ast.TypeMatchMode
import org.babyfish.jimmer.sql.exception.ExecutionException

object TypeMatchModes {

    @JvmStatic
    fun resolve(type: ImmutableType, mode: TypeMatchMode?): TypeMatchMode {
        if (mode == null || mode == TypeMatchMode.AUTO) {
            return if (type.isInstantiable) TypeMatchMode.EXACT else TypeMatchMode.POLYMORPHIC
        }
        return mode
    }

    @JvmStatic
    fun validateExact(type: ImmutableType, mode: TypeMatchMode?, operation: String) {
        if (resolve(type, mode) == TypeMatchMode.EXACT && !type.isInstantiable) {
            throw ExecutionException(
                "Cannot " +
                    operation +
                    " inheritance entity type \"" +
                    type +
                    "\" exactly because it is abstract"
            )
        }
    }

    @JvmStatic
    fun isPolymorphic(type: ImmutableType, mode: TypeMatchMode?): Boolean =
        resolve(type, mode) == TypeMatchMode.POLYMORPHIC
}
