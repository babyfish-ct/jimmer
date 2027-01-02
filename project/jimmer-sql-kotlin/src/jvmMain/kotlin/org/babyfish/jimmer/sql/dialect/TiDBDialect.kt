package org.babyfish.jimmer.sql.dialect

open class TiDBDialect : MySqlStyleDialect() {

    override fun isForeignKeySupported(): Boolean = false
}
