package org.babyfish.jimmer.sql.exception

import org.babyfish.jimmer.sql.runtime.MutationPath

open class CircularDeletionException(
    open val path: MutationPath,
    open val id: Any?
) : RuntimeException(
    "Circular deletion is found, repeated object \"" +
        path.type +
        "(" +
        id +
        ")\" at the path \"" +
        path +
        "\""
)
