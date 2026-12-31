package org.babyfish.jimmer.sql.ast.table.spi

enum class BaseTableSelectionKind(
    private val table: Boolean,
    private val nullable: Boolean
) {
    NON_NULL_TABLE(true, false),

    NULLABLE_TABLE(true, true),

    NON_NULL_EXPRESSION(false, false),

    NULLABLE_EXPRESSION(false, true);

    val isTable: Boolean
        get() = table

    val isNullable: Boolean
        get() = nullable
}
