package org.babyfish.jimmer.sql.ast.impl.mutation

import java.sql.Connection
import org.babyfish.jimmer.meta.ImmutableType
import org.babyfish.jimmer.sql.ast.Expression
import org.babyfish.jimmer.sql.ast.PropExpression
import org.babyfish.jimmer.sql.ast.mutation.MutableInsert
import org.babyfish.jimmer.sql.ast.table.spi.AbstractTypedTable
import org.babyfish.jimmer.sql.ast.table.spi.TableLike
import org.babyfish.jimmer.sql.ast.table.spi.TableProxy
import org.babyfish.jimmer.sql.runtime.JSqlClientImplementor
import java.util.ArrayList
import java.util.Collections

class MutableInsertImpl<S : TableLike<*>> :
    AbstractInsertFromSelectImpl<S>,
    MutableInsert<S> {

    private var conflictIgnored: Boolean = false

    private var inferConflictTargets: Boolean = false

    private var explicitConflictTargets: List<AbstractInsertFromSelectImpl.Target>? = null

    private var resolvedConflictTargets: List<AbstractInsertFromSelectImpl.Target>? = null

    constructor(sqlClient: JSqlClientImplementor, target: TableProxy<*>, source: S) :
        super(sqlClient, target, source)

    constructor(sqlClient: JSqlClientImplementor, targetType: ImmutableType, source: S) :
        super(sqlClient, targetType, source)

    override fun <T> set(target: PropExpression<T>, source: Expression<T>): MutableInsert<S> {
        addAssignment(target, source, null, AbstractInsertFromSelectImpl.Role.INSERT)
        return this
    }

    override fun onConflictDoNothing(): MutableInsert<S> {
        validateMutable()
        conflictIgnored = true
        inferConflictTargets = true
        explicitConflictTargets = null
        resolvedConflictTargets = null
        return this
    }

    override fun onConflictDoNothing(vararg targetProps: PropExpression<*>): MutableInsert<S> {
        validateMutable()
        if (targetProps.isEmpty()) {
            throw IllegalArgumentException(
                "Explicit conflict properties cannot be empty; use onConflictDoNothing() for inference"
            )
        }
        val targets = ArrayList<AbstractInsertFromSelectImpl.Target>(targetProps.size)
        for (targetProp in targetProps) {
            val target = AbstractInsertFromSelectImpl.Target.of(targetProp, sqlClient.metadataStrategy)
            validateTargetForConflict(target)
            targets.add(target)
        }
        conflictIgnored = true
        inferConflictTargets = false
        explicitConflictTargets = targets
        resolvedConflictTargets = null
        return this
    }

    private fun validateTargetForConflict(target: AbstractInsertFromSelectImpl.Target) {
        if (!AbstractTypedTable.__refEquals(getTable<TableLike<*>>(), target.table)) {
            throw IllegalArgumentException(
                "Conflict property \"" + target.prop + "\" does not belong to the mutation target"
            )
        }
        if (!target.prop.isColumnDefinition) {
            throw IllegalArgumentException(
                "Conflict property \"" + target.prop + "\" is not backed by physical columns"
            )
        }
    }

    override fun validateSemantics() {
        if (!conflictIgnored) {
            return
        }
        resolvedConflictTargets = if (inferConflictTargets) {
            inferConflictTargets()
        } else {
            validateUniqueTargets(explicitConflictTargets!!, "conflict target")
        }
    }

    override fun isUpsert(): Boolean =
        false

    override fun isConflictIgnored(): Boolean =
        conflictIgnored

    override fun conflictTargets(): List<AbstractInsertFromSelectImpl.Target> =
        resolvedConflictTargets ?: Collections.emptyList()

    override fun execute(con: Connection?): Int =
        super<AbstractInsertFromSelectImpl>.execute(con)!!
}
