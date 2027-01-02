package org.babyfish.jimmer.runtime

expect fun <R> withNewDraftContext(block: (DraftContext) -> R): R

expect fun resolveDraftObject(ctx: DraftContext, value: Any?): Any?
