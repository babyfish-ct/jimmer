package org.babyfish.jimmer.sql.runtime

import org.babyfish.jimmer.sql.ast.mutation.QueryReason

actual interface ExecutionPurpose {

    actual val type: Type

    actual interface Command : ExecutionPurpose {
        actual val queryReason: QueryReason
    }

    actual enum class Type {
        QUERY,
        UPDATE,
        DELETE,
        LOAD,
        EXPORT,
        MUTATE,
        EVICT,
        COMMAND
    }

    actual companion object {

        @JvmField
        actual val QUERY: ExecutionPurpose = SimpleExecutionPurpose(Type.QUERY)

        @JvmField
        actual val UPDATE: ExecutionPurpose = SimpleExecutionPurpose(Type.UPDATE)

        @JvmField
        actual val LOAD: ExecutionPurpose = SimpleExecutionPurpose(Type.LOAD)

        @JvmField
        actual val EXPORT: ExecutionPurpose = SimpleExecutionPurpose(Type.EXPORT)

        @JvmField
        actual val MUTATE: ExecutionPurpose = SimpleExecutionPurpose(Type.MUTATE)

        @JvmField
        actual val EVICT: ExecutionPurpose = SimpleExecutionPurpose(Type.EVICT)

        @JvmStatic
        actual fun delete(queryReason: QueryReason): Command = DeletePurpose(queryReason)

        @JvmStatic
        actual fun command(queryReason: QueryReason): Command = CommandPurpose(queryReason)
    }
}
