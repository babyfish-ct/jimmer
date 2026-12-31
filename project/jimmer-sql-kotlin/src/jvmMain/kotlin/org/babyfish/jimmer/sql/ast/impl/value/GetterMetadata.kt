package org.babyfish.jimmer.sql.ast.impl.value

import org.babyfish.jimmer.meta.ImmutableProp
import org.babyfish.jimmer.sql.ast.impl.render.AbstractSqlBuilder

interface GetterMetadata {

    val valueProp: ImmutableProp?

    val columnName: String?

    val isForeignKey: Boolean

    val isNullable: Boolean

    val isJson: Boolean

    val hasDefaultValue: Boolean

    fun hasDefaultValue(): Boolean = hasDefaultValue

    val defaultValue: Any?

    val sqlType: Class<*>?

    val sqlTypeName: String?

    fun renderTo(builder: AbstractSqlBuilder<*>)
}
