package org.babyfish.jimmer.sql.runtime

import org.babyfish.jimmer.meta.ImmutableProp
import java.lang.reflect.Modifier
import java.sql.Connection
import java.sql.SQLException
import java.util.ArrayList
import java.util.function.BiFunction
import java.util.function.Function
import java.util.function.Predicate

abstract class AbstractExecutorProxy protected constructor(
    @JvmField protected val raw: Executor
) : Executor {

    final override fun executeBatch(
        con: Connection,
        sql: String,
        generatedIdProp: ImmutableProp?,
        purpose: ExecutionPurpose,
        sqlClient: JSqlClientImplementor,
        constraintViolationTranslatable: Boolean
    ): Executor.BatchContext =
        createBatch(
            raw.executeBatch(
                con,
                sql,
                generatedIdProp,
                purpose,
                sqlClient,
                constraintViolationTranslatable
            )
        )

    override fun openCursor(
        cursorId: Long,
        sql: String,
        variables: List<@JvmSuppressWildcards Any?>,
        variablePositions: List<@JvmSuppressWildcards Int>?,
        purpose: ExecutionPurpose,
        ctx: ExecutorContext?,
        sqlClient: JSqlClientImplementor
    ) {
        raw.openCursor(cursorId, sql, variables, variablePositions, purpose, ctx, sqlClient)
    }

    override fun closeCursor(cursorId: Long) {
        raw.closeCursor(cursorId)
    }

    protected abstract fun recreate(raw: Executor): AbstractExecutorProxy

    protected abstract fun createBatch(raw: Executor.BatchContext): Batch

    protected abstract class Batch(@JvmField protected val raw: Executor.BatchContext) : Executor.BatchContext {

        override fun sqlClient(): JSqlClientImplementor = raw.sqlClient()

        override fun sql(): String = raw.sql()

        override fun purpose(): ExecutionPurpose = raw.purpose()

        override fun ctx(): ExecutorContext? = raw.ctx()

        override fun add(variables: List<@JvmSuppressWildcards Any?>) {
            raw.add(variables)
        }

        override fun execute(
            exceptionTranslator: BiFunction<SQLException, ExceptionTranslator.Args, Exception?>?
        ): IntArray = raw.execute(exceptionTranslator)

        override fun generatedIds(): Array<Any?> = raw.generatedIds()

        override fun addExecutedListener(listener: Runnable?) {
            raw.addExecutedListener(listener)
        }

        override fun close() {
            raw.close()
        }
    }

    fun interface Applier {
        fun applyTo(executor: Executor?): Executor
    }

    companion object {

        @JvmStatic
        protected fun <P : AbstractExecutorProxy> applier(
            proxyType: Class<P>,
            reuse: Predicate<P>,
            creator: Function<Executor, P>
        ): Applier = ApplierImpl(proxyType, reuse, creator)

        @JvmStatic
        @Suppress("UNCHECKED_CAST")
        fun <E : Executor> `as`(executor: Executor, proxyType: Class<E>): E? {
            if (proxyType.isAssignableFrom(executor.javaClass)) {
                return executor as E
            }
            if (executor is AbstractExecutorProxy) {
                        return `as`(executor.raw, proxyType)
            }
            return null
        }
    }

    private class ApplierImpl<P : AbstractExecutorProxy>(
        private val proxyType: Class<P>,
        private val reuse: Predicate<P>,
        private val creator: Function<Executor, P>
    ) : Applier {

        init {
            if (Modifier.isAbstract(proxyType.modifiers)) {
                throw IllegalArgumentException(
                    "Cannot create proxy applier for proxy type \"" +
                        proxyType.name +
                        "\", it should not be abstract type"
                )
            }
        }

        @Suppress("UNCHECKED_CAST")
        override fun applyTo(executor: Executor?): Executor {
            var current = executor ?: DefaultExecutor.INSTANCE

            val executors = ArrayList<Executor>()
            expand(current, executors)

            val itr = executors.listIterator(executors.size)
            var prev: Executor? = null
            var recreated = false
            while (itr.hasPrevious()) {
                var cur = itr.previous()
                if (recreated) {
                    val oldType = cur.javaClass
                    cur = (cur as AbstractExecutorProxy).recreate(prev!!)
                    if (oldType != cur.javaClass) {
                        throw IllegalStateException(
                            "Illegal method \"" +
                                oldType.name +
                                ".recreate\" is illegal, " +
                                "it must return an object whose type is \"" +
                                oldType.name +
                                "\""
                        )
                    }
                } else if (proxyType.isAssignableFrom(cur.javaClass)) {
                    if (reuse.test(cur as P)) {
                        return current
                    }
                    cur = (creator as Function<Executor?, P>).apply(prev)
                    recreated = true
                }
                prev = cur
            }
            return if (recreated) prev!! else creator.apply(current)
        }

        companion object {
            private fun expand(executor: Executor, outputExecutors: MutableList<Executor>) {
                outputExecutors.add(executor)
                if (executor is AbstractExecutorProxy) {
                    expand(executor.raw, outputExecutors)
                }
            }
        }
    }
}
