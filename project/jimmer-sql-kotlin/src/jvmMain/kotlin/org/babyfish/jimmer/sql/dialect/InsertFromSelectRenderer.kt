package org.babyfish.jimmer.sql.dialect

/**
 * Renders a native insert/upsert-from-select statement for a dialect.
 */
interface InsertFromSelectRenderer {

    /**
     * Whether this renderer can preserve all semantics described by `ctx`.
     */
    fun isSupported(ctx: InsertFromSelectContext): Boolean

    /**
     * Whether the native statement exposes enough change images for precise
     * transaction-trigger events.
     */
    fun isTransactionTriggerSupported(ctx: InsertFromSelectContext): Boolean = false

    fun render(ctx: InsertFromSelectContext)
}
