package org.babyfish.jimmer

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
