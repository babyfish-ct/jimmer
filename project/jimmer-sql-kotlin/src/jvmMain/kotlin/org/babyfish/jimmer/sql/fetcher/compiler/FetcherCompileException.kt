package org.babyfish.jimmer.sql.fetcher.compiler

open class FetcherCompileException private constructor(
    val line: Int,
    val charPositionInLine: Int,
    message: String?,
    cause: Throwable?
) : RuntimeException(message, cause) {

    constructor(message: String?, line: Int, charPositionInLine: Int) :
        this(line, charPositionInLine, finalMessage(message, line, charPositionInLine), null)

    constructor(message: String?, cause: Throwable?, line: Int, charPositionInLine: Int) :
        this(line, charPositionInLine, finalMessage(message, line, charPositionInLine), cause)

    open class CodeBasedFilterException(
        message: String?,
        line: Int,
        charPositionInLine: Int
    ) : FetcherCompileException(message, line, charPositionInLine)

    open class CodeBasedRecursionException(
        message: String?,
        line: Int,
        charPositionInLine: Int
    ) : FetcherCompileException(message, line, charPositionInLine)

    companion object {

        private fun finalMessage(message: String?, line: Int, charPositionInLine: Int): String =
            "Cannot compile fetcher(line: $line, position: $charPositionInLine): $message"
    }
}
