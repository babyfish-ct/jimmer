package org.babyfish.jimmer.sql.meta

@Suppress("UNCHECKED_CAST")
private fun <T> unsafeNull(): T = null as T

open class MetadataStrategy(
    schemaStrategy: DatabaseSchemaStrategy?,
    namingStrategy: DatabaseNamingStrategy?,
    foreignKeyStrategy: ForeignKeyStrategy?,
    sqlTypeStrategy: SqlTypeStrategy?,
    scalarTypeStrategy: ScalarTypeStrategy?,
    metaStringResolver: MetaStringResolver?
) {

    open val schemaStrategy: DatabaseSchemaStrategy = schemaStrategy ?: unsafeNull()

    open val namingStrategy: DatabaseNamingStrategy = namingStrategy ?: unsafeNull()

    open val foreignKeyStrategy: ForeignKeyStrategy = foreignKeyStrategy ?: unsafeNull()

    open val sqlTypeStrategy: SqlTypeStrategy = sqlTypeStrategy ?: unsafeNull()

    open val scalarTypeStrategy: ScalarTypeStrategy = scalarTypeStrategy ?: unsafeNull()

    open val metaStringResolver: MetaStringResolver = metaStringResolver ?: unsafeNull()

    override fun hashCode(): Int {
        var result = namingStrategy.hashCode()
        result = 31 * result + foreignKeyStrategy.hashCode()
        result = 31 * result + sqlTypeStrategy.hashCode()
        result = 31 * result + scalarTypeStrategy.hashCode()
        return result
    }

    override fun equals(other: Any?): Boolean {
        if (this === other) return true
        if (other == null || javaClass != other.javaClass) return false
        other as MetadataStrategy
        if (namingStrategy != other.namingStrategy) return false
        if (foreignKeyStrategy != other.foreignKeyStrategy) return false
        if (sqlTypeStrategy != other.sqlTypeStrategy) return false
        return scalarTypeStrategy == other.scalarTypeStrategy
    }

    override fun toString(): String =
        "MetadataStrategy{" +
            "namingStrategy=$namingStrategy, " +
            "foreignKeyStrategy=$foreignKeyStrategy, " +
            "sqlTypeStrategy=$sqlTypeStrategy, " +
            "scalarTypeStrategy=$scalarTypeStrategy" +
            "}"
}
