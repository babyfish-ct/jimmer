package org.babyfish.jimmer.sql.ast.impl.mutation

import org.babyfish.jimmer.runtime.DraftSpi

open class SaveSelfResult(
    @JvmField val detach: Boolean,
    @JvmField val acceptedDrafts: Set<DraftSpi>?
)
