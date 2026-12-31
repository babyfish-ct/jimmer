package org.babyfish.jimmer.sql.dialect

import org.babyfish.jimmer.sql.ast.impl.query.ForUpdate
import org.babyfish.jimmer.sql.ast.impl.render.AbstractSqlBuilder
import org.babyfish.jimmer.sql.ast.query.LockWait

/**
 * MySQL 5.x
 */
open class MySql5Dialect : MySqlStyleDialect() {

    override fun getForEachBatchSize(): Int? = Int.MIN_VALUE

    override fun isExplicitBatchRequired(): Boolean = true

    override fun isBatchDumb(): Boolean = true

    override fun renderForUpdate(builder: AbstractSqlBuilder<*>, forUpdate: ForUpdate) {
        if (forUpdate.getLockMode().isShared || forUpdate.getLockWait() !== LockWait.DEFAULT) {
            throw IllegalArgumentException("MySql5 only support LockMode.UPDATE and LockWait.DEFAULT")
        }
        builder.sql(" for update")
    }
}
