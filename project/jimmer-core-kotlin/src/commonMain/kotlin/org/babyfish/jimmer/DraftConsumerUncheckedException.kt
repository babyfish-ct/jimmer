package org.babyfish.jimmer

/**
 * If [DraftConsumer] throws an exception that is neither
 * `RuntimeException` nor `Error`, wrap that exception and then rethrow.
 */
expect class DraftConsumerUncheckedException : RuntimeException {

    companion object {
        /**
         * If the original exception is `RuntimeException` or `Error`,
         * throws it directly.
         *
         * Otherwise, throws a wrapper whose type is [DraftConsumerUncheckedException].
         *
         * @param ex Original exception
         */
        fun rethrow(ex: Throwable): RuntimeException
    }
}
