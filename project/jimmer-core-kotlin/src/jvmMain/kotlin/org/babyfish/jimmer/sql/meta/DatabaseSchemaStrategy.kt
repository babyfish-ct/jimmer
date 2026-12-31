package org.babyfish.jimmer.sql.meta

import org.babyfish.jimmer.meta.ImmutableProp
import org.babyfish.jimmer.meta.ImmutableType

interface DatabaseSchemaStrategy {

    fun tableSchema(type: ImmutableType): String?

    fun middleTableSchema(prop: ImmutableProp): String?

    fun systemTableSchema(): String? = null

    companion object {

        @JvmField
        val IMPLICIT: DatabaseSchemaStrategy = DefaultDatabaseSchemaStrategy()
    }
}
