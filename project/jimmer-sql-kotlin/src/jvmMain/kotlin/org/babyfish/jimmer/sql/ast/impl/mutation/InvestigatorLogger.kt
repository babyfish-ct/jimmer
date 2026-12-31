package org.babyfish.jimmer.sql.ast.impl.mutation

import org.slf4j.Logger
import org.slf4j.Marker
import org.slf4j.event.Level
import org.slf4j.helpers.CheckReturnValue
import org.slf4j.spi.LoggingEventBuilder
import java.util.ArrayList

class InvestigatorLogger(private val raw: Logger) : Logger {

    private val ops: MutableList<Op> = ArrayList()

    fun submit() {
        for (op in ops) {
            when (op.level) {
                Level.INFO -> if (op.throwable != null) {
                    raw.info(op.fmt, op.throwable)
                } else {
                    raw.info(op.fmt, *op.arguments)
                }
                Level.WARN -> if (op.throwable != null) {
                    raw.warn(op.fmt, op.throwable)
                } else {
                    raw.warn(op.fmt, *op.arguments)
                }
                Level.ERROR -> if (op.throwable != null) {
                    raw.error(op.fmt, op.throwable)
                } else {
                    raw.error(op.fmt, *op.arguments)
                }
                else -> {}
            }
        }
        ops.clear()
    }

    override fun getName(): String =
        raw.name

    override fun makeLoggingEventBuilder(level: Level): LoggingEventBuilder =
        raw.makeLoggingEventBuilder(level)

    @CheckReturnValue
    override fun atLevel(level: Level): LoggingEventBuilder =
        raw.atLevel(level)

    override fun isEnabledForLevel(level: Level): Boolean =
        raw.isEnabledForLevel(level)

    override fun isTraceEnabled(): Boolean =
        raw.isTraceEnabled

    override fun trace(msg: String?) {
        raw.trace(msg)
    }

    override fun trace(format: String?, arg: Any?) {
        raw.trace(format, arg)
    }

    override fun trace(format: String?, arg1: Any?, arg2: Any?) {
        raw.trace(format, arg1, arg2)
    }

    override fun trace(format: String?, vararg arguments: Any?) {
        raw.trace(format, *arguments)
    }

    override fun trace(msg: String?, t: Throwable?) {
        raw.trace(msg, t)
    }

    override fun isTraceEnabled(marker: Marker?): Boolean =
        raw.isTraceEnabled(marker)

    @CheckReturnValue
    override fun atTrace(): LoggingEventBuilder =
        raw.atTrace()

    override fun trace(marker: Marker?, msg: String?) {
        raw.trace(marker, msg)
    }

    override fun trace(marker: Marker?, format: String?, arg: Any?) {
        raw.trace(marker, format, arg)
    }

    override fun trace(marker: Marker?, format: String?, arg1: Any?, arg2: Any?) {
        raw.trace(marker, format, arg1, arg2)
    }

    override fun trace(marker: Marker?, format: String?, vararg argArray: Any?) {
        raw.trace(marker, format, *argArray)
    }

    override fun trace(marker: Marker?, msg: String?, t: Throwable?) {
        raw.trace(marker, msg, t)
    }

    override fun isDebugEnabled(): Boolean =
        raw.isDebugEnabled

    override fun debug(msg: String?) {
        raw.debug(msg)
    }

    override fun debug(format: String?, arg: Any?) {
        raw.debug(format, arg)
    }

    override fun debug(format: String?, arg1: Any?, arg2: Any?) {
        raw.debug(format, arg1, arg2)
    }

    override fun debug(format: String?, vararg arguments: Any?) {
        raw.debug(format, *arguments)
    }

    override fun debug(msg: String?, t: Throwable?) {
        raw.debug(msg, t)
    }

    override fun isDebugEnabled(marker: Marker?): Boolean =
        raw.isDebugEnabled(marker)

    override fun debug(marker: Marker?, msg: String?) {
        raw.debug(marker, msg)
    }

    override fun debug(marker: Marker?, format: String?, arg: Any?) {
        raw.debug(marker, format, arg)
    }

    override fun debug(marker: Marker?, format: String?, arg1: Any?, arg2: Any?) {
        raw.debug(marker, format, arg1, arg2)
    }

    override fun debug(marker: Marker?, format: String?, vararg arguments: Any?) {
        raw.debug(marker, format, *arguments)
    }

    override fun debug(marker: Marker?, msg: String?, t: Throwable?) {
        raw.debug(marker, msg, t)
    }

    @CheckReturnValue
    override fun atDebug(): LoggingEventBuilder =
        raw.atDebug()

    override fun isInfoEnabled(): Boolean =
        raw.isInfoEnabled

    override fun info(msg: String?) {
        if (raw.isInfoEnabled) {
            ops.add(Op(Level.INFO, msg))
        }
    }

    override fun info(format: String?, arg: Any?) {
        if (raw.isInfoEnabled) {
            ops.add(Op(Level.INFO, format, arrayOf<Any?>(arg)))
        }
    }

    override fun info(format: String?, arg1: Any?, arg2: Any?) {
        if (raw.isInfoEnabled) {
            ops.add(Op(Level.INFO, format, arrayOf<Any?>(arg1, arg2)))
        }
    }

    override fun info(format: String?, vararg arguments: Any?) {
        if (raw.isInfoEnabled) {
            ops.add(Op(Level.INFO, format, arguments))
        }
    }

    override fun info(msg: String?, t: Throwable?) {
        if (raw.isInfoEnabled) {
            ops.add(Op(Level.INFO, msg, t))
        }
    }

    override fun isInfoEnabled(marker: Marker?): Boolean =
        raw.isInfoEnabled(marker)

    override fun info(marker: Marker?, msg: String?) {
        raw.info(marker, msg)
    }

    override fun info(marker: Marker?, format: String?, arg: Any?) {
        raw.info(marker, format, arg)
    }

    override fun info(marker: Marker?, format: String?, arg1: Any?, arg2: Any?) {
        raw.info(marker, format, arg1, arg2)
    }

    override fun info(marker: Marker?, format: String?, vararg arguments: Any?) {
        raw.info(marker, format, *arguments)
    }

    override fun info(marker: Marker?, msg: String?, t: Throwable?) {
        raw.info(marker, msg, t)
    }

    @CheckReturnValue
    override fun atInfo(): LoggingEventBuilder =
        raw.atInfo()

    override fun isWarnEnabled(): Boolean =
        raw.isWarnEnabled

    override fun warn(msg: String?) {
        if (raw.isWarnEnabled) {
            ops.add(Op(Level.WARN, msg))
        }
    }

    override fun warn(format: String?, arg: Any?) {
        if (raw.isWarnEnabled) {
            ops.add(Op(Level.WARN, format, arrayOf<Any?>(arg)))
        }
    }

    override fun warn(format: String?, vararg arguments: Any?) {
        if (raw.isWarnEnabled) {
            ops.add(Op(Level.WARN, format, arguments))
        }
    }

    override fun warn(format: String?, arg1: Any?, arg2: Any?) {
        if (raw.isWarnEnabled) {
            ops.add(Op(Level.WARN, format, arrayOf<Any?>(arg1, arg2)))
        }
    }

    override fun warn(msg: String?, t: Throwable?) {
        if (raw.isWarnEnabled) {
            ops.add(Op(Level.WARN, msg, t))
        }
    }

    override fun isWarnEnabled(marker: Marker?): Boolean =
        raw.isWarnEnabled(marker)

    override fun warn(marker: Marker?, msg: String?) {
        raw.warn(marker, msg)
    }

    override fun warn(marker: Marker?, format: String?, arg: Any?) {
        raw.warn(marker, format, arg)
    }

    override fun warn(marker: Marker?, format: String?, arg1: Any?, arg2: Any?) {
        raw.warn(marker, format, arg1, arg2)
    }

    override fun warn(marker: Marker?, format: String?, vararg arguments: Any?) {
        raw.warn(marker, format, *arguments)
    }

    override fun warn(marker: Marker?, msg: String?, t: Throwable?) {
        raw.warn(marker, msg, t)
    }

    @CheckReturnValue
    override fun atWarn(): LoggingEventBuilder =
        raw.atWarn()

    override fun isErrorEnabled(): Boolean =
        raw.isErrorEnabled

    override fun error(msg: String?) {
        if (raw.isErrorEnabled) {
            ops.add(Op(Level.ERROR, msg))
        }
    }

    override fun error(format: String?, arg: Any?) {
        if (raw.isErrorEnabled) {
            ops.add(Op(Level.ERROR, format, arrayOf<Any?>(arg)))
        }
    }

    override fun error(format: String?, arg1: Any?, arg2: Any?) {
        if (raw.isErrorEnabled) {
            ops.add(Op(Level.ERROR, format, arrayOf<Any?>(arg1, arg2)))
        }
    }

    override fun error(format: String?, vararg arguments: Any?) {
        if (raw.isErrorEnabled) {
            ops.add(Op(Level.ERROR, format, arguments))
        }
    }

    override fun error(msg: String?, t: Throwable?) {
        if (raw.isErrorEnabled) {
            ops.add(Op(Level.ERROR, msg, t))
        }
    }

    override fun isErrorEnabled(marker: Marker?): Boolean =
        raw.isErrorEnabled(marker)

    override fun error(marker: Marker?, msg: String?) {
        raw.error(marker, msg)
    }

    override fun error(marker: Marker?, format: String?, arg: Any?) {
        raw.error(marker, format, arg)
    }

    override fun error(marker: Marker?, format: String?, arg1: Any?, arg2: Any?) {
        raw.error(marker, format, arg1, arg2)
    }

    override fun error(marker: Marker?, format: String?, vararg arguments: Any?) {
        raw.error(marker, format, *arguments)
    }

    override fun error(marker: Marker?, msg: String?, t: Throwable?) {
        raw.error(marker, msg, t)
    }

    @CheckReturnValue
    override fun atError(): LoggingEventBuilder =
        raw.atError()

    private class Op(
        val level: Level,
        val fmt: String?,
        val arguments: Array<out Any?>,
        val throwable: Throwable?
    ) {

        constructor(level: Level, fmt: String?) : this(level, fmt, EMPTY_ARGS, null)

        constructor(level: Level, fmt: String?, arguments: Array<out Any?>) :
            this(level, fmt, arguments, null)

        constructor(level: Level, fmt: String?, throwable: Throwable?) :
            this(level, fmt, EMPTY_ARGS, throwable)

        companion object {
            private val EMPTY_ARGS: Array<out Any?> = arrayOfNulls<Any?>(0)
        }
    }
}
