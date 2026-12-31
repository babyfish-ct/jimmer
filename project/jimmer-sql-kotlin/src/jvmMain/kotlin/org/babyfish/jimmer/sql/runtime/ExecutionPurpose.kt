package org.babyfish.jimmer.sql.runtime

import org.babyfish.jimmer.sql.ast.mutation.QueryReason

interface ExecutionPurpose {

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

        @JvmField
        val QUERY: ExecutionPurpose = SimpleExecutionPurpose(Type.QUERY)

        @JvmField
        val UPDATE: ExecutionPurpose = SimpleExecutionPurpose(Type.UPDATE)

        @JvmField
        val LOAD: ExecutionPurpose = SimpleExecutionPurpose(Type.LOAD)

        @JvmField
        val EXPORT: ExecutionPurpose = SimpleExecutionPurpose(Type.EXPORT)

        @JvmField
        val MUTATE: ExecutionPurpose = SimpleExecutionPurpose(Type.MUTATE)

        @JvmField
        val EVICT: ExecutionPurpose = SimpleExecutionPurpose(Type.EVICT)

        @JvmStatic
        fun delete(queryReason: QueryReason): Command = DeletePurpose(queryReason)

        @JvmStatic
        fun command(queryReason: QueryReason): Command = CommandPurpose(queryReason)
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
        if (other == null || javaClass != other.javaClass) return false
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
        if (other == null || javaClass != other.javaClass) return false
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
