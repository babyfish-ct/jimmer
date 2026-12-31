package org.babyfish.jimmer.sql.ast.impl.mutation

import kotlin.jvm.JvmField
import org.babyfish.jimmer.meta.ImmutableType
import org.babyfish.jimmer.sql.ast.mutation.UpdateCondition

class TypedUpdateCondition(
    @JvmField val type: ImmutableType,
    @JvmField val condition: UpdateCondition<*, *>
)
