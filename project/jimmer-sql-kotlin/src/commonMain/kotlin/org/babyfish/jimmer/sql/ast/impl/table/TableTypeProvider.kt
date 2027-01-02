package org.babyfish.jimmer.sql.ast.impl.table

import org.babyfish.jimmer.meta.ImmutableType

interface TableTypeProvider {

    val immutableType: ImmutableType
}
