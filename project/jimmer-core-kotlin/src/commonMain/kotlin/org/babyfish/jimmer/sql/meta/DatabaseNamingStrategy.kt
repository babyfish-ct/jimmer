package org.babyfish.jimmer.sql.meta

import org.babyfish.jimmer.meta.ImmutableProp
import org.babyfish.jimmer.meta.ImmutableType

interface DatabaseNamingStrategy {

    fun tableName(type: ImmutableType): String

    fun sequenceName(type: ImmutableType): String

    fun columnName(prop: ImmutableProp): String

    fun foreignKeyColumnName(prop: ImmutableProp): String

    fun middleTableName(prop: ImmutableProp): String

    fun middleTableBackRefColumnName(prop: ImmutableProp): String

    fun middleTableTargetRefColumnName(prop: ImmutableProp): String
}
