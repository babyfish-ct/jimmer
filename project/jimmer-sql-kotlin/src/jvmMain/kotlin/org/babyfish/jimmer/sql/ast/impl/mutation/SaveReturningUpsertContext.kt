package org.babyfish.jimmer.sql.ast.impl.mutation

import org.babyfish.jimmer.impl.util.Classes
import org.babyfish.jimmer.runtime.DraftSpi
import org.babyfish.jimmer.sql.ast.impl.render.AbstractSqlBuilder
import org.babyfish.jimmer.sql.ast.impl.value.PropertyGetter
import org.babyfish.jimmer.sql.ast.impl.value.ValueGetter
import org.babyfish.jimmer.sql.dialect.Dialect
import org.babyfish.jimmer.sql.runtime.SqlBuilder
import java.util.Collections

class SaveReturningUpsertContext(
    private val returning: SaveReturning,
    private val builder: SqlBuilder,
    private val entities: EntityCollection<DraftSpi>
) : Dialect.UpsertContext {

    override fun hasUpdatedColumns(): Boolean {
        val upsert = returning.upsert!!
        return !upsert.ignoreUpdate &&
            (upsert.assignments.isNotEmpty() ||
                (upsert.updateDiscriminator && upsert.discriminatorGetter != null) ||
                upsert.nullGetters.isNotEmpty())
    }

    override fun hasUpdateCondition(): Boolean =
        returning.updateCondition != null ||
            returning.upsert!!.discriminatorGuardGetter != null

    override fun hasGeneratedId(): Boolean =
        returning.upsert!!.generatedIdProp != null

    override fun isFakeUpdateRequired(): Boolean {
        val upsert = returning.upsert!!
        return upsert.fakeUpdate || upsert.generatedIdProp != null
    }

    override fun isUpdateIgnored(): Boolean =
        returning.upsert!!.ignoreUpdate

    override fun isComplete(): Boolean = false

    override fun isIdInteger(): Boolean {
        val generatedIdProp = returning.upsert!!.generatedIdProp ?: return false
        return Classes.INT_TYPES.contains(generatedIdProp.returnClass)
    }

    override fun hasConflictPredicate(): Boolean =
        returning.upsert!!.conflictPredicate != null

    override fun isCurrentRowReturningRequired(): Boolean = true

    override fun getConflictGetters(): List<ValueGetter> =
        Collections.unmodifiableList(returning.upsert!!.conflictGetters)

    override fun sql(sql: String): Dialect.UpsertContext {
        builder.sql(sql)
        return this
    }

    override fun sql(getter: ValueGetter): Dialect.UpsertContext {
        builder.sql(getter)
        return this
    }

    override fun enter(type: AbstractSqlBuilder.ScopeType): Dialect.UpsertContext {
        builder.enter(type)
        return this
    }

    override fun separator(): Dialect.UpsertContext {
        builder.separator()
        return this
    }

    override fun leave(): Dialect.UpsertContext {
        builder.leave()
        return this
    }

    private fun tableName(): String =
        returning.tableType.getTableName(returning.ctx.options.sqlClient.metadataStrategy)

    override fun appendTableName(): Dialect.UpsertContext {
        builder.sql(tableName())
        return this
    }

    override fun appendInsertedColumns(prefix: String): Dialect.UpsertContext {
        for (sourceValue in returning.sourceValues) {
            builder.separator().sql(prefix).sql(sourceValue.getter)
        }
        return this
    }

    override fun appendConflictColumns(): Dialect.UpsertContext {
        for (getter in returning.upsert!!.conflictGetters) {
            builder.separator().sql(getter)
        }
        return this
    }

    override fun appendConflictPredicate(alias: String?): Dialect.UpsertContext {
        val conflictPredicate = returning.upsert!!.conflictPredicate
        if (conflictPredicate != null) {
            builder.logicalDeleteConflictPredicate(conflictPredicate, alias)
        }
        return this
    }

    override fun appendInsertingValues(): Dialect.UpsertContext {
        SaveReturningSql.appendSourceValues(returning, builder, entities.iterator().next())
        return this
    }

    override fun appendInsertingRows(): Dialect.UpsertContext {
        SaveReturningSql.appendSourceTuples(returning, builder, entities)
        return this
    }

    override fun appendUpdatingAssignments(
        targetPrefix: String,
        targetSuffix: String,
        sourcePrefix: String,
        sourceSuffix: String
    ): Dialect.UpsertContext {
        val upsert = returning.upsert!!
        val discriminatorGetter = upsert.discriminatorGetter
        if (upsert.updateDiscriminator && discriminatorGetter != null) {
            builder.separator()
                .sql(discriminatorGetter)
                .sql(" = ")
                .sql(sourcePrefix)
                .sql(discriminatorGetter)
                .sql(sourceSuffix)
        }
        for (getter in upsert.nullGetters) {
            builder.separator()
                .sql(getter)
                .sql(" = null")
        }
        for (assignment in upsert.assignments) {
            val getter = assignment.target
            builder.separator()
                .sql(getter)
                .sql(" = ")
            appendUpdatingValue(assignment, targetPrefix, targetSuffix, sourcePrefix, sourceSuffix)
        }
        return this
    }

    override fun appendFakeUpdateAssignment(
        targetPrefix: String,
        targetSuffix: String
    ): Dialect.UpsertContext {
        val getter = Operator.fakeUpdateGetter(
            returning.ctx.options.sqlClient,
            returning.tableType
        )
        builder.sql(Dialect.FAKE_UPDATE_COMMENT)
            .sql(" ")
            .sql(getter)
            .sql(" = ")
            .sql(targetPrefix)
            .sql(getter)
            .sql(targetSuffix)
        return this
    }

    override fun appendConditionalUpdatingAssignments(
        sourcePrefix: String,
        sourceSuffix: String,
        valuePrefix: String,
        valueSuffix: String
    ): Dialect.UpsertContext {
        val upsert = returning.upsert!!
        val discriminatorGetter = upsert.discriminatorGetter
        if (upsert.updateDiscriminator && discriminatorGetter != null) {
            appendConditionalUpdatingAssignment(
                discriminatorGetter,
                sourcePrefix,
                sourceSuffix
            ) {
                builder.sql(valuePrefix).sql(discriminatorGetter).sql(valueSuffix)
            }
        }
        for (getter in upsert.nullGetters) {
            appendConditionalUpdatingAssignment(getter, sourcePrefix, sourceSuffix) {
                builder.sql("null")
            }
        }
        for (assignment in upsert.assignments) {
            val getter = assignment.target
            appendConditionalUpdatingAssignment(getter, sourcePrefix, sourceSuffix) {
                appendUpdatingValue(assignment, "", "", valuePrefix, valueSuffix)
            }
        }
        return this
    }

    override fun appendUpdateCondition(
        targetPrefix: String,
        targetSuffix: String,
        sourcePrefix: String,
        sourceSuffix: String
    ): Dialect.UpsertContext {
        var hasPrevious = false
        val updateCondition = returning.updateCondition
        if (updateCondition != null) {
            updateCondition.append(builder, targetPrefix, targetSuffix, sourcePrefix, sourceSuffix)
            hasPrevious = true
        }
        val discriminatorGuardGetter = returning.upsert!!.discriminatorGuardGetter
        if (discriminatorGuardGetter != null) {
            if (hasPrevious) {
                builder.sql(" and ")
            }
            builder
                .sql(targetPrefix)
                .sql(discriminatorGuardGetter)
                .sql(targetSuffix)
                .sql(" = ")
                .sql(sourcePrefix)
                .sql(discriminatorGuardGetter)
                .sql(sourceSuffix)
        }
        return this
    }

    override fun appendGeneratedId(): Dialect.UpsertContext {
        val idGetter = returning.idGetter
        if (idGetter != null) {
            builder.sql(idGetter)
        }
        return this
    }

    override fun appendReturning(prefix: String): Dialect.UpsertContext {
        SaveReturningSql.appendReturning(returning, builder, prefix)
        return this
    }

    override fun appendId(): Dialect.UpsertContext {
        val idGetter = returning.idGetter
        if (idGetter != null) {
            builder.sql(idGetter)
        }
        return this
    }

    private fun appendConditionalUpdatingAssignment(
        getter: PropertyGetter,
        sourcePrefix: String,
        sourceSuffix: String,
        valueAppender: () -> Unit
    ) {
        builder.separator()
            .sql(getter)
            .sql(" = if(")
        appendUpdateCondition("", "", sourcePrefix, sourceSuffix)
        builder.sql(", ")
        valueAppender()
        builder.sql(", ").sql(getter).sql(")")
    }

    private fun appendUpdatingValue(
        assignment: SaveAssignment,
        targetPrefix: String,
        targetSuffix: String,
        inputPrefix: String,
        inputSuffix: String
    ) {
        Operator.renderAssignmentValue(
            builder,
            assignment,
            targetPrefix,
            targetSuffix,
            inputPrefix,
            inputSuffix
        )
    }
}
