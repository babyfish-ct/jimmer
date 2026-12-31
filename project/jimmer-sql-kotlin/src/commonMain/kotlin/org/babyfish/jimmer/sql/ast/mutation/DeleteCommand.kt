package org.babyfish.jimmer.sql.ast.mutation

import org.babyfish.jimmer.meta.ImmutableProp
import org.babyfish.jimmer.meta.TypedProp
import org.babyfish.jimmer.sql.DissociateAction
import org.babyfish.jimmer.sql.ast.Executable
import org.babyfish.jimmer.sql.ast.TypeMatchMode

interface DeleteCommand : Executable<DeleteResult> {

    fun setMode(mode: DeleteMode): DeleteCommand

    fun setTypeMatchMode(mode: TypeMatchMode): DeleteCommand

    fun setMaxCommandJoinCount(count: Int): DeleteCommand

    fun setDissociateAction(
        prop: TypedProp.Reference<*, *>,
        dissociateAction: DissociateAction
    ): DeleteCommand =
        setDissociateAction(prop.unwrap(), dissociateAction)

    fun setDissociateAction(prop: ImmutableProp, dissociateAction: DissociateAction): DeleteCommand

    fun setDumbBatchAcceptable(): DeleteCommand = setDumbBatchAcceptable(true)

    fun setDumbBatchAcceptable(acceptable: Boolean): DeleteCommand

    fun setTransactionRequired(required: Boolean): DeleteCommand
}
