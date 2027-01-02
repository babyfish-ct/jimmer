package org.babyfish.jimmer.sql.fetcher.impl

import org.babyfish.jimmer.sql.ast.PropExpression
import org.babyfish.jimmer.sql.ast.Selection
import org.babyfish.jimmer.sql.fetcher.DtoMetadata
import org.babyfish.jimmer.sql.fetcher.Fetcher
import java.util.function.Function

interface FetcherSelection<T> : Selection<T> {

    val path: FetchPath?

    val fetcher: Fetcher<*>

    val dtoMetadata: DtoMetadata<*, *>?
        get() = null

    val embeddedPropExpression: PropExpression.Embedded<*>?

    val converter: Function<*, *>?
}
