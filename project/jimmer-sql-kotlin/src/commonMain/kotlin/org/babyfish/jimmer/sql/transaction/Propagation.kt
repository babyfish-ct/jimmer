package org.babyfish.jimmer.sql.transaction

enum class Propagation {
    REQUIRED,
    REQUIRES_NEW,
    SUPPORTS,
    NOT_SUPPORTED,
    NEVER,
    MANDATORY
}
