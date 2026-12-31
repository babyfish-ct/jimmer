package org.babyfish.jimmer.sql.ast.impl.query

import org.babyfish.jimmer.sql.ast.query.TypedBaseQuery
import org.babyfish.jimmer.sql.ast.table.RecursiveRef
import org.babyfish.jimmer.sql.ast.table.spi.TableLike

interface RecursiveBaseQueryCreator<T : TableLike<*>> {

    fun create(recursiveRef: RecursiveRef<T>): TypedBaseQuery<T>
}
