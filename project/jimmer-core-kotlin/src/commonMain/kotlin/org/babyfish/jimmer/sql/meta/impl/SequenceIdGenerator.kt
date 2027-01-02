package org.babyfish.jimmer.sql.meta.impl

import org.babyfish.jimmer.sql.meta.IdGenerator

class SequenceIdGenerator(
    val sequenceName: String
) : IdGenerator
