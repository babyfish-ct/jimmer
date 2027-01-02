package org.babyfish.jimmer.sql.ast.impl.mutation

import org.babyfish.jimmer.sql.runtime.AbstractExecutorProxy
import org.babyfish.jimmer.sql.runtime.ExceptionTranslator
import org.babyfish.jimmer.sql.runtime.Executor
import org.babyfish.jimmer.sql.runtime.ExecutorForLog
import org.babyfish.jimmer.sql.runtime.JSqlClientImplementor
import org.slf4j.event.Level

object Investigators {

    @JvmStatic
    fun toInvestigatorSqlClient(
        sqlClient: JSqlClientImplementor,
        args: ExceptionTranslator.Args?
    ): JSqlClientImplementor {
        val executorLog = AbstractExecutorProxy.`as`(
            sqlClient.executor,
            ExecutorForLog::class.java
        )
        if (executorLog == null || executorLog.getLogger() is InvestigatorLogger) {
            return sqlClient
        }
        val investigatorLogger = InvestigatorLogger(executorLog.getLogger())
        if (args is Executor.BatchContext) {
            args.addExecutedListener(Runnable(investigatorLogger::submit))
        }
        return sqlClient.executor(
            ExecutorForLog.wrap(sqlClient.executor, investigatorLogger, Level.INFO)
        )
    }
}
