package org.babyfish.jimmer.sql.ast.impl.mutation

import org.babyfish.jimmer.runtime.DraftSpi
import org.babyfish.jimmer.sql.ast.impl.render.AbstractSqlBuilder
import org.babyfish.jimmer.sql.dialect.Dialect
import org.babyfish.jimmer.sql.runtime.SqlBuilder

class SaveReturningInsertContext(
    private val returning: SaveReturning,
    private val builder: SqlBuilder,
    private val entities: EntityCollection<DraftSpi>
) : Dialect.InsertReturningContext {

    override fun sql(sql: String): Dialect.InsertReturningContext {
        builder.sql(sql)
        return this
    }

    override fun enter(type: AbstractSqlBuilder.ScopeType): Dialect.InsertReturningContext {
        builder.enter(type)
        return this
    }

    override fun separator(): Dialect.InsertReturningContext {
        builder.separator()
        return this
    }

    override fun leave(): Dialect.InsertReturningContext {
        builder.leave()
        return this
    }

    override fun appendTableName(): Dialect.InsertReturningContext {
        builder.sql(
            returning.tableType.getTableName(returning.ctx.options.sqlClient.metadataStrategy)
        )
        return this
    }

    override fun appendInsertedColumns(): Dialect.InsertReturningContext {
        SaveReturningSql.appendSourceColumns(returning, builder)
        return this
    }

    override fun appendInsertingValues(): Dialect.InsertReturningContext {
        SaveReturningSql.appendSourceTuples(returning, builder, entities)
        return this
    }

    override fun appendReturning(prefix: String): Dialect.InsertReturningContext {
        SaveReturningSql.appendReturning(returning, builder, prefix)
        return this
    }
}
