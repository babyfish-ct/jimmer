package org.babyfish.jimmer.sql.ast.impl.mutation

import org.babyfish.jimmer.meta.ImmutableProp
import org.babyfish.jimmer.sql.ast.impl.value.PropertyGetter

class SaveReturningColumns(
    @JvmField val getters: List<PropertyGetter>,
    @JvmField val props: List<ImmutableProp>,
    @JvmField val matchIndexes: List<Int>,
    @JvmField val logicalDeletedIndex: Int
)
