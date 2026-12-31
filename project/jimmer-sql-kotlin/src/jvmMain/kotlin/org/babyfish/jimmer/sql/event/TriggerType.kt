package org.babyfish.jimmer.sql.event

enum class TriggerType {
    BINLOG_ONLY,

    /**
     * The original intention of the transaction trigger was to facilitate users who were
     * too lazy to even set up a binlog infrastructure.
     *
     * However, as mutations (DML, save commands) have evolved to become increasingly
     * advanced, transaction triggers have had a growing impact on software architecture
     * and an ever-increasing impact on performance. Therefore:
     *
     * - Transaction triggers will first be marked as `@Deprecated`.
     * - More advanced mutation features may check the `TriggerType` and, if it
     *   is not [BINLOG_ONLY], directly throw an exception to explicitly indicate
     *   that it is not supported.
     *
     * Users are requested to gradually stop relying on transaction triggers.
     */
    @Deprecated("Transaction triggers are deprecated due to architectural and performance concerns. Please migrate away from relying on them.")
    TRANSACTION_ONLY,

    /**
     * The original intention of the transaction trigger was to facilitate users who were
     * too lazy to even set up a binlog infrastructure.
     *
     * However, as mutations (DML, save commands) have evolved to become increasingly
     * advanced, transaction triggers have had a growing impact on software architecture
     * and an ever-increasing impact on performance. Therefore:
     *
     * - Transaction triggers will first be marked as `@Deprecated`.
     * - More advanced mutation features may check the `TriggerType` and, if it
     *   is not [BINLOG_ONLY], directly throw an exception to explicitly indicate
     *   that it is not supported.
     *
     * Users are requested to gradually stop relying on transaction triggers.
     */
    @Deprecated("Transaction triggers are deprecated due to architectural and performance concerns. Please migrate away from relying on them.")
    BOTH
}
