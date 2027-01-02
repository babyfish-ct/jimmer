package org.babyfish.jimmer.sql.ast.impl.mutation

import org.babyfish.jimmer.meta.ImmutableProp
import org.babyfish.jimmer.meta.ImmutableType
import org.babyfish.jimmer.sql.ast.impl.value.PropertyGetter
import org.babyfish.jimmer.sql.ast.mutation.AbstractEntitySaveCommand
import org.babyfish.jimmer.sql.ast.mutation.SaveAssignmentExpression
import org.babyfish.jimmer.sql.ast.mutation.UnloadedVersionBehavior
import org.babyfish.jimmer.sql.ast.mutation.UpdateCondition
import org.babyfish.jimmer.sql.ast.table.Table

interface SaveCommandImplementor : AbstractEntitySaveCommand {

    fun setForceMatchedUpdate(): AbstractEntitySaveCommand

    fun setExactConflictTargetRequired(byKey: Boolean): AbstractEntitySaveCommand

    fun setEntityOptimisticLock(
        type: ImmutableType,
        behavior: UnloadedVersionBehavior,
        condition: UpdateCondition<Any, Table<Any>>
    ): AbstractEntitySaveCommand

    fun setEntityAssignment(
        prop: ImmutableProp,
        expression: SaveAssignmentExpression<*, *, *>
    ): AbstractEntitySaveCommand

    fun setEntityAssignment(target: PropertyGetter, expression: SaveAssignmentExpression<*, *, *>): AbstractEntitySaveCommand

    fun setEntityUpdateWhere(
        type: ImmutableType,
        condition: UpdateCondition<*, *>
    ): AbstractEntitySaveCommand
}
