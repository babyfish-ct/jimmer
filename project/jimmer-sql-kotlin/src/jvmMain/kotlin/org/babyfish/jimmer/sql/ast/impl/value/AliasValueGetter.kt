package org.babyfish.jimmer.sql.ast.impl.value

import org.babyfish.jimmer.meta.ImmutableProp
import org.babyfish.jimmer.sql.ast.impl.render.AbstractSqlBuilder

class AliasValueGetter(
    private val alias: String,
    private val raw: ValueGetter
) : ValueGetter, GetterMetadata {

    override fun get(value: Any?): Any? = raw.get(value)

    override fun metadata(): GetterMetadata = this

    override val valueProp: ImmutableProp?
        get() = null

    override val columnName: String?
        get() = raw.metadata().columnName

    override val isForeignKey: Boolean
        get() = raw.metadata().isForeignKey

    override val isNullable: Boolean
        get() = raw.metadata().isNullable

    override val isJson: Boolean
        get() = raw.metadata().isJson

    override val hasDefaultValue: Boolean
        get() = raw.metadata().hasDefaultValue

    override val defaultValue: Any?
        get() = raw.metadata().defaultValue

    override val sqlType: Class<*>?
        get() = raw.metadata().sqlType

    override val sqlTypeName: String?
        get() = raw.metadata().sqlTypeName

    override fun renderTo(builder: AbstractSqlBuilder<*>) {
        builder.sql(alias).sql(".").sql(metadata().columnName!!)
    }
}
