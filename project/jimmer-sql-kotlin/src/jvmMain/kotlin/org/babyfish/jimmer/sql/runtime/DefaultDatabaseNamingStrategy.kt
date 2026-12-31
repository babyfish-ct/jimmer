package org.babyfish.jimmer.sql.runtime

import org.babyfish.jimmer.impl.util.StringUtil
import org.babyfish.jimmer.meta.ImmutableProp
import org.babyfish.jimmer.meta.ImmutableType
import org.babyfish.jimmer.sql.meta.DatabaseNamingStrategy

open class DefaultDatabaseNamingStrategy protected constructor(
    private val lowercase: Boolean
) : DatabaseNamingStrategy {

    override fun tableName(type: ImmutableType): String =
        snake(type.javaClass.simpleName)

    override fun sequenceName(type: ImmutableType): String =
        snake(type.javaClass.simpleName) +
            (if (lowercase) "_id_seq" else "_ID_SEQ")

    override fun columnName(prop: ImmutableProp): String =
        snake(prop.name)

    override fun foreignKeyColumnName(prop: ImmutableProp): String =
        snake(prop.name) +
            (if (lowercase) "_id" else "_ID")

    override fun middleTableName(prop: ImmutableProp): String =
        snake(prop.declaringType.javaClass.simpleName) +
            '_' +
            snake(prop.targetType.javaClass.simpleName) +
            (if (lowercase) "_mapping" else "_MAPPING")

    override fun middleTableBackRefColumnName(prop: ImmutableProp): String =
        snake(prop.declaringType.javaClass.simpleName) +
            (if (lowercase) "_id" else "_ID")

    override fun middleTableTargetRefColumnName(prop: ImmutableProp): String =
        snake(prop.targetType.javaClass.simpleName) +
            (if (lowercase) "_id" else "_ID")

    protected open fun snake(text: String): String =
        StringUtil.snake(text, if (lowercase) StringUtil.SnakeCase.LOWER else StringUtil.SnakeCase.UPPER)

    companion object {

        @JvmField
        val UPPER_CASE: DefaultDatabaseNamingStrategy = DefaultDatabaseNamingStrategy(false)

        @JvmField
        val LOWER_CASE: DefaultDatabaseNamingStrategy = DefaultDatabaseNamingStrategy(true)
    }
}
