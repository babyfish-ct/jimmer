package org.babyfish.jimmer.sql.dialect

enum class InsertFromSelectMode {
    INSERT,
    INSERT_IF_ABSENT,
    UPSERT
}
