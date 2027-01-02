package org.babyfish.jimmer.sql.ast.impl.mutation

import org.babyfish.jimmer.meta.ImmutableProp
import org.babyfish.jimmer.meta.ImmutableType
import org.babyfish.jimmer.sql.DissociateAction
import org.babyfish.jimmer.sql.ast.TypeMatchMode
import org.babyfish.jimmer.sql.ast.impl.mutation.AbstractCommandImpl.ConnectionCfg
import org.babyfish.jimmer.sql.ast.impl.mutation.AbstractCommandImpl.Cfg
import org.babyfish.jimmer.sql.ast.impl.mutation.AbstractCommandImpl.DeleteModeCfg
import org.babyfish.jimmer.sql.ast.impl.mutation.AbstractCommandImpl.DissociationActionCfg
import org.babyfish.jimmer.sql.ast.impl.mutation.AbstractCommandImpl.DumbBatchAcceptableCfg
import org.babyfish.jimmer.sql.ast.impl.mutation.AbstractCommandImpl.ListNode
import org.babyfish.jimmer.sql.ast.impl.mutation.AbstractCommandImpl.MapNode
import org.babyfish.jimmer.sql.ast.impl.mutation.AbstractCommandImpl.MaxCommandJoinCountCfg
import org.babyfish.jimmer.sql.ast.impl.mutation.AbstractCommandImpl.RootCfg
import org.babyfish.jimmer.sql.ast.impl.mutation.AbstractCommandImpl.TransactionRequiredCfg
import org.babyfish.jimmer.sql.ast.impl.mutation.AbstractCommandImpl.TypeMatchModeCfg
import org.babyfish.jimmer.sql.ast.mutation.DeleteCommand
import org.babyfish.jimmer.sql.ast.mutation.DeleteMode
import org.babyfish.jimmer.sql.ast.mutation.DeleteResult
import org.babyfish.jimmer.sql.event.TriggerType
import org.babyfish.jimmer.sql.event.Triggers
import org.babyfish.jimmer.sql.runtime.Converters
import org.babyfish.jimmer.sql.runtime.ExceptionTranslator
import org.babyfish.jimmer.sql.runtime.Executor
import org.babyfish.jimmer.sql.runtime.JSqlClientImplementor
import java.sql.Connection
import java.util.HashMap
import java.util.Objects
import java.util.function.Function

open class DeleteCommandImpl private constructor(
    cfg: Cfg
) : AbstractCommandImpl(cfg), DeleteCommand {

    constructor(
        sqlClient: JSqlClientImplementor,
        con: Connection?,
        type: ImmutableType,
        ids: Iterable<*>
    ) : this(initialCfg(sqlClient, con, type, ids))

    override fun execute(con: Connection?): DeleteResult {
        val options: OptionsImpl = options()
        return options
            .sqlClient
            .connectionManager
            .execute(
                if (con == null) options.connection else con,
                Function<Connection, DeleteResult> { this.executeImpl(it) }
            )
    }

    private fun executeImpl(con: Connection): DeleteResult {
        val options: OptionsImpl = options()
        if (options.isTransactionRequired) {
            Executor.validateMutationConnection(con)
        }
        val binLogOnly = options.sqlClient.triggerType == TriggerType.BINLOG_ONLY
        val argument = options.argument!!
        val deleter = Deleter(
            argument.type,
            options,
            con,
            if (binLogOnly) null else MutationTrigger(),
            HashMap()
        )
        @Suppress("UNCHECKED_CAST")
        deleter.addIds(argument.ids as Collection<Any?>)
        return deleter.execute()
    }

    override fun createOptions(): OptionsImpl = OptionsImpl(cfg)

    override fun setMode(mode: DeleteMode): DeleteCommand =
        DeleteCommandImpl(DeleteModeCfg(cfg, mode))

    override fun setTypeMatchMode(mode: TypeMatchMode): DeleteCommand =
        DeleteCommandImpl(TypeMatchModeCfg(cfg, mode))

    override fun setMaxCommandJoinCount(count: Int): DeleteCommand =
        DeleteCommandImpl(MaxCommandJoinCountCfg(cfg, count))

    override fun setDissociateAction(prop: ImmutableProp, dissociateAction: DissociateAction): DeleteCommand =
        DeleteCommandImpl(DissociationActionCfg(cfg, prop, dissociateAction))

    override fun setDumbBatchAcceptable(acceptable: Boolean): DeleteCommand =
        DeleteCommandImpl(DumbBatchAcceptableCfg(cfg, acceptable))

    override fun setTransactionRequired(required: Boolean): DeleteCommand =
        DeleteCommandImpl(TransactionRequiredCfg(cfg, required))

    class Argument(
        @JvmField val type: ImmutableType,
        @JvmField val ids: Iterable<*>
    ) {
        init {
            if (!type.isEntity) {
                throw IllegalArgumentException(
                    "Cannot delete object whose type is \"" +
                        type +
                        "\" because that type is not entity"
                )
            }
            val idProp = type.idProp!!
            val idClass: Class<*> = idProp.elementClass
            for (id in ids) {
                if (Converters.tryConvert(id, idClass) == null) {
                    throw IllegalArgumentException(
                        "The type of \"" +
                            idProp +
                            "\" must be \"" +
                            idClass.name +
                            "\""
                    )
                }
            }
        }
    }

    class OptionsImpl : DeleteOptions {

        override val sqlClient: JSqlClientImplementor

        override val connection: Connection?

        override val mode: DeleteMode

        override val typeMatchMode: TypeMatchMode

        override val maxCommandJoinCount: Int

        override val exceptionTranslator: ExceptionTranslator<*>?

        private val dissociateActionMap: Map<ImmutableProp, DissociateAction>

        private val dumbBatchAcceptable: Boolean

        override val isTransactionRequired: Boolean

        @JvmField
        var argument: Argument? = null

        constructor(cfg: Cfg) {
            val rootCfg = cfg.`as`(RootCfg::class.java)
            val connectionCfg = cfg.`as`(ConnectionCfg::class.java)
            val deleteModeCfg = cfg.`as`(DeleteModeCfg::class.java)
            val typeMatchModeCfg = cfg.`as`(TypeMatchModeCfg::class.java)
            val maxCommandJoinCountCfg = cfg.`as`(MaxCommandJoinCountCfg::class.java)
            val exceptionTranslatorCfg = cfg.`as`(AbstractEntitySaveCommandImpl.ExceptionTranslatorCfg::class.java)
            val dissociationActionCfg = cfg.`as`(DissociationActionCfg::class.java)
            val dumbBatchAcceptableCfg = cfg.`as`(DumbBatchAcceptableCfg::class.java)
            val transactionRequiredCfg = cfg.`as`(TransactionRequiredCfg::class.java)

            sqlClient = rootCfg!!.sqlClient
            connection = connectionCfg?.con
            mode = deleteModeCfg?.mode ?: DeleteMode.AUTO
            typeMatchMode = typeMatchModeCfg?.mode ?: TypeMatchMode.AUTO
            maxCommandJoinCount = maxCommandJoinCountCfg?.maxCommandJoinCount
                ?: sqlClient.maxCommandJoinCount

            val exceptionTranslators = ArrayList<ExceptionTranslator<*>>()
            sqlClient.exceptionTranslator?.let { exceptionTranslators.add(it) }
            exceptionTranslators.addAll(
                ListNode.toList(exceptionTranslatorCfg, Function { it?.listNode })
            )
            exceptionTranslator = ExceptionTranslator.of(exceptionTranslators)
            isTransactionRequired = transactionRequiredCfg?.required
                ?: sqlClient.isMutationTransactionRequired
            dissociateActionMap = MapNode.toMap(dissociationActionCfg, Function { it?.mapNode })
            dumbBatchAcceptable = dumbBatchAcceptableCfg != null && dumbBatchAcceptableCfg.acceptable
            argument = rootCfg.argument as Argument?
        }

        constructor(
            sqlClient: JSqlClientImplementor,
            con: Connection?
        ) : this(sqlClient, con, DeleteMode.PHYSICAL)

        constructor(
            sqlClient: JSqlClientImplementor,
            con: Connection?,
            mode: DeleteMode
        ) : this(sqlClient, con, mode, TypeMatchMode.AUTO)

        constructor(
            sqlClient: JSqlClientImplementor,
            con: Connection?,
            mode: DeleteMode,
            typeMatchMode: TypeMatchMode?
        ) {
            this.sqlClient = sqlClient
            this.connection = con
            this.mode = mode
            this.typeMatchMode = typeMatchMode ?: TypeMatchMode.AUTO
            this.maxCommandJoinCount = sqlClient.maxCommandJoinCount
            this.exceptionTranslator = sqlClient.exceptionTranslator
            this.dissociateActionMap = emptyMap()
            this.dumbBatchAcceptable = sqlClient.dialect.isBatchDumb()
            this.isTransactionRequired = sqlClient.isMutationTransactionRequired
            this.argument = null
        }

        fun getArgument(): Argument? = argument

        override fun getDissociateAction(backReferenceProp: ImmutableProp): DissociateAction {
            var action = dissociateActionMap[backReferenceProp] ?: backReferenceProp.dissociateAction
            if (action == DissociateAction.NONE) {
                action = if (sqlClient.isDefaultDissociationActionCheckable) {
                    DissociateAction.CHECK
                } else {
                    DissociateAction.LAX
                }
            }
            return action
        }

        override val isBatchForbidden: Boolean
            get() = sqlClient.isBatchForbidden(dumbBatchAcceptable)

        override val triggers: Triggers?
            get() = if (sqlClient.triggerType == TriggerType.BINLOG_ONLY) {
                null
            } else {
                sqlClient.getTriggers(true)
            }

        override fun hashCode(): Int =
            Objects.hash(sqlClient, mode, dissociateActionMap)

        override fun toString(): String =
            "Data{" +
                "sqlClient=" + sqlClient +
                ", mode=" + mode +
                ", dissociateActionMap=" + dissociateActionMap +
                '}'
    }

    private companion object {

        @JvmStatic
        fun initialCfg(
            sqlClient: JSqlClientImplementor,
            con: Connection?,
            type: ImmutableType,
            ids: Iterable<*>
        ): Cfg {
            var cfg: Cfg = RootCfg(sqlClient, Argument(type, ids))
            if (con != null) {
                cfg = ConnectionCfg(cfg, con)
            }
            return cfg
        }
    }
}
