package org.babyfish.jimmer.sql.runtime
import kotlin.jvm.JvmStatic

/**
 * Native runtime exception translator composition. JVM adds reflection-based
 * exception type filtering; Native delegates to the platform-neutral chain.
 */
class RuntimeExceptionTranslator private constructor(
    private val delegate: ExceptionTranslator<Exception>
) : ExceptionTranslator<Exception> {

    override fun translate(exception: Exception, args: ExceptionTranslator.Args?): Exception? =
        delegate.translate(exception, args)

    companion object {

        @JvmStatic
        fun of(translators: Collection<ExceptionTranslator<*>>?): RuntimeExceptionTranslator? =
            ExceptionTranslator.of(translators)?.let { RuntimeExceptionTranslator(it) }
    }
}
