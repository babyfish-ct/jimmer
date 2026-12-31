package org.babyfish.jimmer.runtime

actual fun <R> withNewDraftContext(block: (DraftContext) -> R): R =
    Internal.requiresNewDraftContext(block)

actual fun resolveDraftObject(ctx: DraftContext, value: Any?): Any? =
    ctx.resolveObject(value)
