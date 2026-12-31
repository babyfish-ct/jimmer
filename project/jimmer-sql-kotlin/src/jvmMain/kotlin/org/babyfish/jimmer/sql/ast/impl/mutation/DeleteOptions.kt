package org.babyfish.jimmer.sql.ast.impl.mutation

import org.babyfish.jimmer.meta.ImmutableProp
import org.babyfish.jimmer.sql.DissociateAction
import org.babyfish.jimmer.sql.ast.TypeMatchMode
import org.babyfish.jimmer.sql.ast.mutation.DeleteMode
import org.babyfish.jimmer.sql.event.Triggers
import org.babyfish.jimmer.sql.runtime.ExceptionTranslator
import org.babyfish.jimmer.sql.runtime.JSqlClientImplementor
import java.sql.Connection

interface DeleteOptions {

    val sqlClient: JSqlClientImplementor

    val connection: Connection?

    val mode: DeleteMode

    val typeMatchMode: TypeMatchMode

    val maxCommandJoinCount: Int

    fun getDissociateAction(backReferenceProp: ImmutableProp): DissociateAction

    val isBatchForbidden: Boolean

    val exceptionTranslator: ExceptionTranslator<*>?

    val isTransactionRequired: Boolean

    val triggers: Triggers?

    fun toMode(mode: DeleteMode): DeleteOptions {
        if (this.mode == mode) {
            return this
        }
        return DeleteOptionsWrapper(this, mode)
    }

    companion object {
        @JvmStatic
        fun detach(options: SaveOptions): DeleteOptions =
            DetachOptions(options)
    }
}

class DeleteOptionsWrapper(
    raw: DeleteOptions,
    override val mode: DeleteMode
) : DeleteOptions {

    private val raw: DeleteOptions = unwrap(raw)

    override val sqlClient: JSqlClientImplementor
        get() = raw.sqlClient

    override val connection: Connection?
        get() = raw.connection

    override val typeMatchMode: TypeMatchMode
        get() = raw.typeMatchMode

    override val maxCommandJoinCount: Int
        get() = raw.maxCommandJoinCount

    override val exceptionTranslator: ExceptionTranslator<*>?
        get() = raw.exceptionTranslator

    override val isTransactionRequired: Boolean
        get() = raw.isTransactionRequired

    override fun getDissociateAction(backReferenceProp: ImmutableProp): DissociateAction =
        raw.getDissociateAction(backReferenceProp)

    override val isBatchForbidden: Boolean
        get() = false

    override val triggers: Triggers?
        get() = raw.triggers

    private companion object {
        fun unwrap(options: DeleteOptions): DeleteOptions =
            if (options is DeleteOptionsWrapper) {
                unwrap(options.raw)
            } else {
                options
            }
    }
}

class DetachOptions(
    private val saveOptions: SaveOptions
) : DeleteOptions {

    override val sqlClient: JSqlClientImplementor
        get() = saveOptions.sqlClient

    override val connection: Connection?
        get() = saveOptions.connection

    override val mode: DeleteMode
        get() = saveOptions.deleteMode

    override val typeMatchMode: TypeMatchMode
        get() = TypeMatchMode.AUTO

    override val maxCommandJoinCount: Int
        get() = saveOptions.maxCommandJoinCount

    override fun getDissociateAction(backReferenceProp: ImmutableProp): DissociateAction {
        val action = saveOptions.getDissociateAction(backReferenceProp)
        return when (action) {
            DissociateAction.NONE ->
                if (sqlClient.isDefaultDissociationActionCheckable) {
                    DissociateAction.CHECK
                } else {
                    DissociateAction.LAX
                }
            DissociateAction.LAX,
            DissociateAction.CHECK,
            DissociateAction.SET_NULL,
            DissociateAction.DELETE -> action
            else -> DissociateAction.DELETE
        }
    }

    override val isBatchForbidden: Boolean
        get() = false

    override val exceptionTranslator: ExceptionTranslator<*>?
        get() = null

    override val isTransactionRequired: Boolean
        get() = saveOptions.isTransactionRequired

    override val triggers: Triggers?
        get() = saveOptions.triggers
}
