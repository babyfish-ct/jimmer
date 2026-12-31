package org.babyfish.jimmer

/**
 * If [DraftConsumer] throws an exception that is neither
 * `RuntimeException` nor `Error`, wrap that exception and then rethrow.
 */
actual class DraftConsumerUncheckedException private constructor(ex: Throwable) : RuntimeException(
    "Cannot produce immutable because an checked exception " +
        "is raised in draft consumer lambda expression",
    ex
) {

    init {
        if (ex is RuntimeException || ex is Error) {
            throw IllegalArgumentException(
                "DraftConsumerUncheckedException cannot wrap RuntimeException or Error"
            )
        }
    }

    actual companion object {

        /**
         * If the original exception is `RuntimeException` or `Error`,
         * throws it directly.
         *
         * Otherwise, throws a wrapper whose type is [DraftConsumerUncheckedException].
         *
         * @param ex Original exception
         */
        @JvmStatic
        actual fun rethrow(ex: Throwable): RuntimeException {
            if (ex is RuntimeException) {
                throw ex
            }
            if (ex is Error) {
                throw ex
            }
            throw DraftConsumerUncheckedException(ex)
        }
    }
}
