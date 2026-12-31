package org.babyfish.jimmer.sql.exception

open class ExecutionException : RuntimeException {

    constructor(message: String?) : super(message)

    constructor(message: String?, cause: Throwable?) : super(message, cause)
}
