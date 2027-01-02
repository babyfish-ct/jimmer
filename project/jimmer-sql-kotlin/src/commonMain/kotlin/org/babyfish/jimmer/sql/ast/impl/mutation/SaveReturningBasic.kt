package org.babyfish.jimmer.sql.ast.impl.mutation

import kotlin.jvm.JvmField

import org.babyfish.jimmer.meta.LogicalDeletedInfo
import org.babyfish.jimmer.sql.fetcher.Fetcher
import org.babyfish.jimmer.sql.runtime.LogicalDeletedBehavior

class SaveReturningBasic(
    @JvmField val fetcher: Fetcher<*>,
    @JvmField val logicalDeletedInfo: LogicalDeletedInfo?,
    @JvmField val logicalDeletedBehavior: LogicalDeletedBehavior
)
