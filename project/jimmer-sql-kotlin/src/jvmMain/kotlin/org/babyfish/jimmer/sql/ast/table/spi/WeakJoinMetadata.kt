package org.babyfish.jimmer.sql.ast.table.spi

open class WeakJoinMetadata(
    private val sourceBaseTableValue: Boolean,
    private val targetBaseTableValue: Boolean,
    private val sourceEntityTypeValue: Class<*>?,
    private val targetEntityTypeValue: Class<*>?
) {

    open val isSourceBaseTable: Boolean
        get() = sourceBaseTableValue

    open val isTargetBaseTable: Boolean
        get() = targetBaseTableValue

    open val sourceEntityType: Class<*>?
        get() = sourceEntityTypeValue

    open val targetEntityType: Class<*>?
        get() = targetEntityTypeValue

    override fun toString(): String =
        "WeakJoinMetadata{" +
            "sourceBaseTable=$sourceBaseTableValue, " +
            "targetBaseTable=$targetBaseTableValue, " +
            "sourceEntityType=$sourceEntityTypeValue, " +
            "targetEntityType=$targetEntityTypeValue" +
            "}"
}
