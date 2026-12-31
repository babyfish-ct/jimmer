package org.babyfish.jimmer.sql.runtime

actual fun interface ExceptionTranslator<E : Exception> {

    actual fun translate(exception: E, args: Args?): Exception?

    actual interface Args {
        actual fun sqlClient(): SqlClientImplementor
        actual fun sql(): String
        actual fun purpose(): ExecutionPurpose
        actual fun ctx(): ExecutorContext?
    }

    actual companion object {
        @Suppress("UNCHECKED_CAST")
        actual fun of(
            translators: Collection<ExceptionTranslator<*>>?
        ): ExceptionTranslator<Exception>? {
            if (translators == null) return null
            val list = translators.filterNotNull()
            if (list.isEmpty()) return null
            val snapshot = list.toList()
            return ExceptionTranslator { exception, args ->
                var current: Exception = exception
                for (translator in snapshot) {
                    val translated = (translator as ExceptionTranslator<Exception>)
                        .translate(current, args)
                    if (translated != null && translated !== current) {
                        current = translated
                    }
                }
                current
            }
        }
    }
}
