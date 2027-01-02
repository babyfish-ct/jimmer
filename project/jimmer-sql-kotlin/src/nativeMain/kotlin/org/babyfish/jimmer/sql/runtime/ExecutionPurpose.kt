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

        actual val QUERY: ExecutionPurpose = SimpleExecutionPurpose(Type.QUERY)

        actual val UPDATE: ExecutionPurpose = SimpleExecutionPurpose(Type.UPDATE)

        actual val LOAD: ExecutionPurpose = SimpleExecutionPurpose(Type.LOAD)

        actual val EXPORT: ExecutionPurpose = SimpleExecutionPurpose(Type.EXPORT)

        actual val MUTATE: ExecutionPurpose = SimpleExecutionPurpose(Type.MUTATE)

        actual val EVICT: ExecutionPurpose = SimpleExecutionPurpose(Type.EVICT)

        actual fun delete(queryReason: QueryReason): Command = DeletePurpose(queryReason)

        actual fun command(queryReason: QueryReason): Command = CommandPurpose(queryReason)
    }
}
