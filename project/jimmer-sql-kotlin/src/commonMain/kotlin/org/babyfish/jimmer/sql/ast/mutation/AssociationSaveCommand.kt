package org.babyfish.jimmer.sql.ast.mutation

import org.babyfish.jimmer.lang.NewChain
import org.babyfish.jimmer.sql.ast.Executable

interface AssociationSaveCommand : Executable<Int> {

    @NewChain
    fun ignoreConflict(checkExistence: Boolean?): AssociationSaveCommand

    @NewChain
    fun deleteUnnecessary(deleteUnnecessary: Boolean?): AssociationSaveCommand
}
