package org.babyfish.jimmer.sql.ast.query

import kotlin.jvm.JvmField

/**
 * This type has been moved into `jimmer-core`,
 * its new name is [org.babyfish.jimmer.meta.NullOrderMode]
 */
@Deprecated("This type has been moved into jimmer-core, its new name is org.babyfish.jimmer.meta.NullOrderMode")
open class NullOrderMode private constructor() {

    companion object {

        @JvmField
        var UNSPECIFIED: org.babyfish.jimmer.meta.NullOrderMode =
            org.babyfish.jimmer.meta.NullOrderMode.UNSPECIFIED

        @JvmField
        var NULLS_FIRST: org.babyfish.jimmer.meta.NullOrderMode =
            org.babyfish.jimmer.meta.NullOrderMode.NULLS_FIRST

        @JvmField
        var NULLS_LAST: org.babyfish.jimmer.meta.NullOrderMode =
            org.babyfish.jimmer.meta.NullOrderMode.NULLS_LAST
    }
}
