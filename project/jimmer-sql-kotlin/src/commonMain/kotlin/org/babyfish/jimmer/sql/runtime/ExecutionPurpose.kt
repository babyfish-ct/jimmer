package org.babyfish.jimmer.sql.runtime

import org.babyfish.jimmer.sql.ast.mutation.QueryReason

expect interface ExecutionPurpose {

    val type: Type

    interface Command : ExecutionPurpose {
        val queryReason: QueryReason
    }

    enum class Type {
        QUERY,
        UPDATE,
        DELETE,
        LOAD,
        EXPORT,
        MUTATE,
        EVICT,
        COMMAND
    }

    companion object {

        val QUERY: ExecutionPurpose

        val UPDATE: ExecutionPurpose

        val LOAD: ExecutionPurpose

        val EXPORT: ExecutionPurpose

        val MUTATE: ExecutionPurpose

        val EVICT: ExecutionPurpose

        fun delete(queryReason: QueryReason): Command

        fun command(queryReason: QueryReason): Command
    }
}

internal class SimpleExecutionPurpose(
    override val type: ExecutionPurpose.Type
) : ExecutionPurpose {

    override fun toString(): String = type.name
}

internal class DeletePurpose(
    override val queryReason: QueryReason
) : ExecutionPurpose.Command {

    override val type: ExecutionPurpose.Type
        get() = ExecutionPurpose.Type.COMMAND

    override fun equals(other: Any?): Boolean {
        if (this === other) return true
        if (other == null || other::class != this::class) return false
        val dp = other as DeletePurpose
        return queryReason == dp.queryReason
    }

    override fun hashCode(): Int = queryReason.hashCode()

    override fun toString(): String =
        if (queryReason == QueryReason.NONE) {
            "DELETE"
        } else {
            "DELETE(${queryReason.name})"
        }
}

internal class CommandPurpose(
    override val queryReason: QueryReason
) : ExecutionPurpose.Command {

    override val type: ExecutionPurpose.Type
        get() = ExecutionPurpose.Type.COMMAND

    override fun equals(other: Any?): Boolean {
        if (this === other) return true
        if (other == null || other::class != this::class) return false
        val cp = other as CommandPurpose
        return queryReason == cp.queryReason
    }

    override fun hashCode(): Int = queryReason.hashCode()

    override fun toString(): String =
        if (queryReason == QueryReason.NONE) {
            "COMMAND"
        } else {
            "COMMAND(${queryReason.name})"
        }
}
