package org.babyfish.jimmer.sql.ast.impl.mutation

import kotlin.jvm.JvmField
import org.babyfish.jimmer.meta.ImmutableType
import org.babyfish.jimmer.sql.ast.mutation.SaveAssignmentExpression

class SaveAssignmentLambda(
    @JvmField val type: ImmutableType,
    @JvmField val expression: SaveAssignmentExpression<*, *, *>
)
