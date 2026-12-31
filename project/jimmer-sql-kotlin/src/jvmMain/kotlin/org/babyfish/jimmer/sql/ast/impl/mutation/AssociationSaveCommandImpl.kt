package org.babyfish.jimmer.sql.ast.impl.mutation

import org.babyfish.jimmer.sql.ast.mutation.AssociationSaveCommand
import java.sql.Connection

class AssociationSaveCommandImpl(
    private val executable: AssociationExecutable
) : AssociationSaveCommand {

    override fun execute(con: Connection?): Int =
        executable
            .sqlClient
            .connectionManager
            .execute(con) { this.executeImpl(it) }

    override fun ignoreConflict(checkExistence: Boolean?): AssociationSaveCommand {
        val newExecutable = executable.setCheckExistence(checkExistence)
        if (newExecutable === executable) {
            return this
        }
        return AssociationSaveCommandImpl(newExecutable)
    }

    override fun deleteUnnecessary(deleteUnnecessary: Boolean?): AssociationSaveCommand {
        val newExecutable = executable.setDeleteUnnecessary(deleteUnnecessary)
        if (newExecutable === executable) {
            return this
        }
        return AssociationSaveCommandImpl(newExecutable)
    }

    private fun executeImpl(con: Connection?): Int = executable.execute(con)

    fun executeWithCheckingExistence(con: Connection?): Int = executable.execute(con, true)
}
