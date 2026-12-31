package org.babyfish.jimmer.sql.ast.impl.mutation

enum class DisconnectingType {
    CHECKING,
    NONE,
    SET_NULL,
    LOGICAL_DELETE,
    PHYSICAL_DELETE;

    fun isDelete(): Boolean =
        this == LOGICAL_DELETE || this == PHYSICAL_DELETE
}
