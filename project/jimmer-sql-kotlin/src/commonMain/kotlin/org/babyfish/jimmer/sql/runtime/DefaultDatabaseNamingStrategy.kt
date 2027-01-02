package org.babyfish.jimmer.sql.runtime

import org.babyfish.jimmer.meta.ImmutableProp
import org.babyfish.jimmer.meta.ImmutableType
import org.babyfish.jimmer.impl.util.StringUtil
import org.babyfish.jimmer.meta.immutableTypeSimpleName
import org.babyfish.jimmer.sql.meta.DatabaseNamingStrategy

open class DefaultDatabaseNamingStrategy protected constructor(
    private val lowercase: Boolean
) : DatabaseNamingStrategy {

    override fun tableName(type: ImmutableType): String =
        snake(immutableTypeSimpleName(type))

    override fun sequenceName(type: ImmutableType): String =
        snake(immutableTypeSimpleName(type)) +
            (if (lowercase) "_id_seq" else "_ID_SEQ")

    override fun columnName(prop: ImmutableProp): String =
        snake(prop.name)

    override fun foreignKeyColumnName(prop: ImmutableProp): String =
        snake(prop.name) +
            (if (lowercase) "_id" else "_ID")

    override fun middleTableName(prop: ImmutableProp): String =
        snake(immutableTypeSimpleName(prop.declaringType)) +
            '_' +
            snake(immutableTypeSimpleName(prop.targetType)) +
            (if (lowercase) "_mapping" else "_MAPPING")

    override fun middleTableBackRefColumnName(prop: ImmutableProp): String =
        snake(immutableTypeSimpleName(prop.declaringType)) +
            (if (lowercase) "_id" else "_ID")

    override fun middleTableTargetRefColumnName(prop: ImmutableProp): String =
        snake(immutableTypeSimpleName(prop.targetType)) +
            (if (lowercase) "_id" else "_ID")

    protected open fun snake(text: String): String =
        StringUtil.snake(
            text,
            if (lowercase) StringUtil.SnakeCase.LOWER else StringUtil.SnakeCase.UPPER
        )

    companion object {

        val UPPER_CASE: DefaultDatabaseNamingStrategy = DefaultDatabaseNamingStrategy(false)

        val LOWER_CASE: DefaultDatabaseNamingStrategy = DefaultDatabaseNamingStrategy(true)
    }
}

