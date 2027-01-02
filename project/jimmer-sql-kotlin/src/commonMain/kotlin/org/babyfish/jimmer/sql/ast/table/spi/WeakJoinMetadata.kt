package org.babyfish.jimmer.sql.ast.table.spi

import org.babyfish.jimmer.sql.compat.PlatformClass

open class WeakJoinMetadata(
    private val sourceBaseTableValue: Boolean,
    private val targetBaseTableValue: Boolean,
    private val sourceEntityTypeValue: PlatformClass<*>?,
    private val targetEntityTypeValue: PlatformClass<*>?
) {

    open val isSourceBaseTable: Boolean
        get() = sourceBaseTableValue

    open val isTargetBaseTable: Boolean
        get() = targetBaseTableValue

    open val sourceEntityType: PlatformClass<*>?
        get() = sourceEntityTypeValue

    open val targetEntityType: PlatformClass<*>?
        get() = targetEntityTypeValue

    override fun toString(): String =
        "WeakJoinMetadata{" +
            "sourceBaseTable=$sourceBaseTableValue, " +
            "targetBaseTable=$targetBaseTableValue, " +
            "sourceEntityType=$sourceEntityTypeValue, " +
            "targetEntityType=$targetEntityTypeValue" +
            "}"
}
