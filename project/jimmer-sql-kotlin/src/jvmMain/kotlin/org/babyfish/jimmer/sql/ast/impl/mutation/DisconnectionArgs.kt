package org.babyfish.jimmer.sql.ast.impl.mutation

import org.babyfish.jimmer.lang.Ref

class DisconnectionArgs {

    @JvmField
    val deletedIds: Collection<Any?>?

    @JvmField
    val retainedIdPairs: IdPairs.Retain?

    @JvmField
    val caller: ChildTableOperator?

    @JvmField
    val fireEvents: Boolean

    @JvmField
    val logicalDeletedValueRef: Ref<Any?>?

    @JvmField
    val force: Boolean

    private constructor(
        deleteIds: Collection<Any?>?,
        retainedIdPairs: IdPairs.Retain?,
        caller: ChildTableOperator?
    ) {
        this.deletedIds = deleteIds
        this.retainedIdPairs = retainedIdPairs
        this.caller = caller
        this.fireEvents = false
        this.logicalDeletedValueRef = null
        this.force = false
    }

    constructor(base: DisconnectionArgs, caller: ChildTableOperator?) {
        this.deletedIds = base.deletedIds
        this.retainedIdPairs = base.retainedIdPairs
        this.caller = caller
        this.fireEvents = base.fireEvents
        this.logicalDeletedValueRef = base.logicalDeletedValueRef
        this.force = base.force
    }

    private constructor(base: DisconnectionArgs, fireEvents: Boolean) {
        this.deletedIds = base.deletedIds
        this.retainedIdPairs = base.retainedIdPairs
        this.caller = base.caller
        this.fireEvents = fireEvents
        this.logicalDeletedValueRef = base.logicalDeletedValueRef
        this.force = base.force
    }

    private constructor(base: DisconnectionArgs, logicalDeletedValueRef: Ref<Any?>) {
        this.deletedIds = base.deletedIds
        this.retainedIdPairs = base.retainedIdPairs
        this.caller = base.caller
        this.fireEvents = base.fireEvents
        this.logicalDeletedValueRef = logicalDeletedValueRef
        this.force = base.force
    }

    private constructor(base: DisconnectionArgs, force: Int) {
        this.deletedIds = base.deletedIds
        this.retainedIdPairs = base.retainedIdPairs
        this.caller = base.caller
        this.fireEvents = base.fireEvents
        this.logicalDeletedValueRef = base.logicalDeletedValueRef
        this.force = force != 0
    }

    fun withCaller(caller: ChildTableOperator?): DisconnectionArgs {
        if (this.caller === caller) {
            return this
        }
        return DisconnectionArgs(this, caller)
    }

    fun withTrigger(enabled: Boolean): DisconnectionArgs {
        if (fireEvents == enabled) {
            return this
        }
        return DisconnectionArgs(this, enabled)
    }

    fun withLogicalDeletedValue(logicalDeletedValue: Any?): DisconnectionArgs =
        DisconnectionArgs(this, Ref.of(logicalDeletedValue))

    fun withForce(force: Boolean): DisconnectionArgs {
        if (this.force == force) {
            return this
        }
        return DisconnectionArgs(this, if (force) 1 else 0)
    }

    fun isEmpty(): Boolean {
        if (deletedIds != null) {
            return deletedIds.isEmpty()
        }
        return retainedIdPairs!!.isEmpty()
    }

    companion object {
        @JvmStatic
        fun delete(ids: Collection<Any?>?, owner: ChildTableOperator?): DisconnectionArgs =
            DisconnectionArgs(ids, null, owner)

        @JvmStatic
        fun retain(idPairs: IdPairs.Retain, owner: ChildTableOperator?): DisconnectionArgs =
            DisconnectionArgs(null, idPairs, owner)
    }
}
