package org.babyfish.jimmer.sql.runtime

expect fun interface ExceptionTranslator<E : Exception> {

    fun translate(exception: E, args: Args?): Exception?

    interface Args {
        fun sqlClient(): SqlClientImplementor
        fun sql(): String
        fun purpose(): ExecutionPurpose
        fun ctx(): ExecutorContext?
    }

    companion object {
        fun of(translators: Collection<ExceptionTranslator<*>>?): ExceptionTranslator<Exception>?
    }
}
