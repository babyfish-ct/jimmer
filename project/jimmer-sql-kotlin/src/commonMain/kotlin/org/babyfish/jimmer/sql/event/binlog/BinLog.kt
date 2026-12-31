package org.babyfish.jimmer.sql.event.binlog

import org.babyfish.jimmer.json.Node

/**
 * Accepts row-change events from an external CDC/binlog/message-queue integration
 * and converts them into Jimmer trigger events.
 */
interface BinLog {

    /**
     * Accept a row-change event without a custom reason.
     *
     * @param tableName The changed table name. See
     * [accept] for the name resolution contract.
     * @param oldData The old row data, or `null` for insert events
     * @param newData The new row data, or `null` for delete events
     */
    fun accept(tableName: String, oldData: Node?, newData: Node?)

    /**
     * Accept a row-change event.
     *
     * The `tableName` can be either unqualified, such as `BOOK`, or
     * database/schema-qualified, such as `PUBLIC.BOOK`. Qualified names are
     * resolved exactly first. If no exact managed table is found, Jimmer falls back
     * to suffix lookup, so `PUBLIC.BOOK` can still match an entity mapped to
     * `BOOK`.
     *
     * For CDC streams that include several databases/schemas with the same table
     * names, pass the database/schema-qualified table name and map the corresponding
     * entities to qualified table names as well. Otherwise an unqualified fallback
     * cannot distinguish which physical table produced the event.
     *
     * - For MySQL, use the database name as the qualifying prefix.
     * - For PostgreSQL, use the schema name as the qualifying prefix.
     *
     * @param tableName The changed table name
     * @param oldData The old row data, or `null` for insert events
     * @param newData The new row data, or `null` for delete events
     * @param reason Optional reason propagated to trigger events
     */
    fun accept(tableName: String, oldData: Node?, newData: Node?, reason: String?)
}
