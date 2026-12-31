package org.babyfish.jimmer.sql.ast.impl.mutation

import java.sql.Connection
import org.babyfish.jimmer.meta.ImmutableType
import org.babyfish.jimmer.sql.ast.Expression
import org.babyfish.jimmer.sql.ast.Predicate
import org.babyfish.jimmer.sql.ast.PropExpression
import org.babyfish.jimmer.sql.ast.mutation.MutableUpsert
import org.babyfish.jimmer.sql.ast.table.spi.TableLike
import org.babyfish.jimmer.sql.ast.table.spi.TableProxy
import org.babyfish.jimmer.sql.runtime.JSqlClientImplementor
import java.util.ArrayList
import java.util.Collections

class MutableUpsertImpl<S : TableLike<*>> :
    AbstractInsertFromSelectImpl<S>,
    MutableUpsert<S> {

    private var keyTargets: List<AbstractInsertFromSelectImpl.Target>? = null

    constructor(sqlClient: JSqlClientImplementor, target: TableProxy<*>, source: S) :
        super(sqlClient, target, source)

    constructor(sqlClient: JSqlClientImplementor, targetType: ImmutableType, source: S) :
        super(sqlClient, targetType, source)

    override fun <T> key(target: PropExpression<T>, source: Expression<T>): MutableUpsert<S> {
        addAssignment(target, source, null, AbstractInsertFromSelectImpl.Role.KEY)
        return this
    }

    override fun <T> insert(target: PropExpression<T>, source: Expression<T>): MutableUpsert<S> {
        addAssignment(target, source, null, AbstractInsertFromSelectImpl.Role.INSERT)
        return this
    }

    override fun <T> update(target: PropExpression<T>, expression: Expression<T>): MutableUpsert<S> {
        addAssignment(target, null, expression, AbstractInsertFromSelectImpl.Role.UPDATE)
        return this
    }

    override fun <T> merge(target: PropExpression<T>, source: Expression<T>): MutableUpsert<S> {
        addAssignment(target, source, source, AbstractInsertFromSelectImpl.Role.MERGE)
        return this
    }

    override fun <T> merge(
        target: PropExpression<T>,
        insertSource: Expression<T>,
        updateExpression: Expression<T>
    ): MutableUpsert<S> {
        addAssignment(target, insertSource, updateExpression, AbstractInsertFromSelectImpl.Role.MERGE)
        return this
    }

    override fun updateWhere(vararg predicates: Predicate?): MutableUpsert<S> {
        addUpdatePredicates(*predicates)
        return this
    }

    override fun validateSemantics() {
        val targets = ArrayList<AbstractInsertFromSelectImpl.Target>()
        for (assignment in assignments.values) {
            if (assignment.role == AbstractInsertFromSelectImpl.Role.KEY) {
                targets.add(assignment.target)
            }
        }
        if (targets.isEmpty()) {
            throw IllegalStateException("At least one key assignment is required for upsert")
        }
        keyTargets = validateUniqueTargets(targets, "upsert key")
    }

    override fun isUpsert(): Boolean =
        true

    override fun isConflictIgnored(): Boolean =
        false

    override fun conflictTargets(): List<AbstractInsertFromSelectImpl.Target> =
        keyTargets ?: Collections.emptyList()

    override fun execute(con: Connection?): Int =
        super<AbstractInsertFromSelectImpl>.execute(con)!!
}
