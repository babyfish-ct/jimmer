package org.babyfish.jimmer.sql.ast.impl.mutation

import org.babyfish.jimmer.runtime.DraftSpi

class SaveOperation(
    @JvmField val saver: Saver,
    @JvmField val drafts: List<DraftSpi>,
    @JvmField val preHandler: PreHandler,
    @JvmField val ownerAcceptanceRequired: Boolean
)
