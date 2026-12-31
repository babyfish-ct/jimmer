package org.babyfish.jimmer.sql.meta

import org.babyfish.jimmer.meta.ImmutableProp
import org.babyfish.jimmer.meta.ImmutableType

open class DefaultDatabaseSchemaStrategy(
    private val schema: String?
) : DatabaseSchemaStrategy {

    constructor() : this(null)

    override fun tableSchema(type: ImmutableType): String? = schema

    override fun middleTableSchema(prop: ImmutableProp): String? = schema

    override fun systemTableSchema(): String? = schema

    override fun toString(): String = "DefaultDatabaseSchemaStrategy{schema='$schema'}"
}
