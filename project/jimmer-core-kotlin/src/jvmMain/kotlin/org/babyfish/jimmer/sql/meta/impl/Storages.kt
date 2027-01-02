package org.babyfish.jimmer.sql.meta.impl

import org.babyfish.jimmer.impl.util.Classes
import org.babyfish.jimmer.lang.Generics
import org.babyfish.jimmer.meta.EmbeddedLevel
import org.babyfish.jimmer.meta.ImmutableProp
import org.babyfish.jimmer.meta.ImmutableType
import org.babyfish.jimmer.meta.LogicalDeletedInfo
import org.babyfish.jimmer.meta.ModelException
import org.babyfish.jimmer.meta.impl.Utils
import org.babyfish.jimmer.sql.*
import org.babyfish.jimmer.sql.meta.*
import java.util.Arrays
import java.util.HashMap
import java.util.HashSet
import java.util.LinkedHashMap

object Storages {

    @JvmStatic
    fun of(prop: ImmutableProp, strategy: MetadataStrategy): Storage? {
        if (!prop.hasStorage()) {
            return null
        }
        val namingStrategy = strategy.namingStrategy
        val annotation = prop.associationAnnotation
        if (annotation == null) {
            if (prop.isEmbedded(EmbeddedLevel.SCALAR)) {
                return EmbeddedTree(prop).toEmbeddedColumns(strategy)
            }
            val column = prop.getAnnotation(Column::class.java)
            val columnName = column?.name ?: ""
            val result = sqlType(prop, column, strategy)
            return SingleColumn(
                if (columnName.isEmpty()) {
                    namingStrategy.columnName(prop)
                } else {
                    Utils.resolveMetaString(columnName, strategy.metaStringResolver)
                },
                false,
                result.elementType,
                result.type
            )
        }
        var storage: Storage? = middleTable(prop, strategy, false)
        if (storage == null) {
            storage = joinColumn(prop, strategy, false)
        }
        if (storage == null) {
            storage = if (prop.associationAnnotation is ManyToMany) {
                middleTable(prop, strategy, true)
            } else {
                joinColumn(prop, strategy, true)
            }
        }
        return storage
    }

    private fun sqlType(
        prop: ImmutableProp,
        column: Column?,
        strategy: MetadataStrategy
    ): SqlTypeResult {
        val sqlTypeStrategy = strategy.sqlTypeStrategy
        val scalarTypeStrategy = strategy.scalarTypeStrategy
        if (column != null && column.sqlType.isNotEmpty()) {
            if (prop.returnClass.isArray || Collection::class.java.isAssignableFrom(prop.returnClass)) {
                throw ModelException(
                    "Illegal property \"" +
                        prop +
                        "\", the \"sqlType\" of \"@" +
                        Column::class.java.name +
                        "\" cannot be set because the property is array or list"
                )
            }
            return SqlTypeResult(null, column.sqlType)
        }
        if (column != null && column.sqlElementType.isNotEmpty()) {
            if (!prop.returnClass.isArray && !Collection::class.java.isAssignableFrom(prop.returnClass)) {
                throw ModelException(
                    "Illegal property \"" +
                        prop +
                        "\", the \"sqlElementType\" of \"@" +
                        Column::class.java.name +
                        "\" cannot be set because it is neither array nor collection"
                )
            }
            if (prop.returnClass == ByteArray::class.java) {
                throw ModelException(
                    "Illegal property \"" +
                        prop +
                        "\", the \"sqlElementType\" of \"@" +
                        Column::class.java.name +
                        "\" cannot be set because byte[] array is considered as binary data, not array"
                )
            }
            return SqlTypeResult(
                column.sqlElementType,
                column.sqlElementType + sqlTypeStrategy.arrayTypeSuffix()
            )
        }
        var elementType: Class<*>? = null
        var isArray = false
        val overriddenSqlClass = scalarTypeStrategy.getOverriddenSqlType(prop)
        if (overriddenSqlClass != null) {
            isArray = overriddenSqlClass.isArray && overriddenSqlClass != ByteArray::class.java
            elementType = if (isArray) overriddenSqlClass.componentType else overriddenSqlClass
        } else if (prop.returnClass.isArray && prop.returnClass != ByteArray::class.java) {
            elementType = prop.returnClass.componentType
            isArray = true
        } else if (Collection::class.java.isAssignableFrom(prop.returnClass)) {
            val types = Generics.getTypeArguments(prop.genericType, Collection::class.java)
            if (types.isNotEmpty()) {
                val type = types[0]
                if (type is Class<*>) {
                    elementType = type
                    isArray = true
                }
            }
        } else {
            elementType = prop.returnClass
        }
        val nonNullElementType = elementType ?: return SqlTypeResult.NIL
        val primitiveType = Classes.primitiveTypeOf(nonNullElementType)
        val name = sqlTypeStrategy.sqlType(primitiveType) ?: return SqlTypeResult.NIL
        return if (isArray) {
            SqlTypeResult(name, name + sqlTypeStrategy.arrayTypeSuffix())
        } else {
            SqlTypeResult(null, name)
        }
    }

    private fun joinColumn(
        prop: ImmutableProp,
        strategy: MetadataStrategy,
        force: Boolean
    ): ColumnDefinition? {
        val joinColumn = prop.getAnnotation(JoinColumn::class.java)
        val joinColumns = prop.getAnnotation(JoinColumns::class.java)
        if (joinColumn == null && joinColumns == null && !force) {
            return null
        }
        val columns: Array<JoinColumnObj>? = if (joinColumns != null) {
            JoinColumnObj.array(prop, false, joinColumns.value, strategy)
        } else {
            JoinColumnObj.array(prop, false, joinColumn, strategy)
        }
        val definition: ColumnDefinition?
        try {
            definition = joinDefinition(columns, prop.targetType!!, strategy)
        } catch (ex: IllegalJoinColumnCount) {
            throw ModelException(
                "Illegal property \"" +
                    prop +
                    "\", it has " +
                    ex.actual +
                    " join column(s), but the referenced property \"" +
                    prop.targetType!!.idProp +
                    "\" has " +
                    ex.expect +
                    " join column(s)"
            )
        } catch (ex: NoReference) {
            throw ModelException(
                "Illegal property \"" +
                    prop +
                    "\", the `referencedColumnName` of join columns " +
                    "must be set when multiple join columns are used"
            )
        } catch (ex: ReferenceNothing) {
            throw ModelException(
                "Illegal property \"" +
                    prop +
                    "\", the `referencedColumnName` \"" +
                    ex.ref +
                    "\" is illegal, it must reference one columns of target id " +
                    "(Now, foreign key references to non-id column is not supported)"
            )
        } catch (ex: SourceConflict) {
            throw ModelException(
                "Illegal property \"" +
                    prop +
                    "\", conflict column name \"" +
                    ex.name +
                    "\" in several join columns"
            )
        } catch (ex: TargetConflict) {
            throw ModelException(
                "Illegal property \"" +
                    prop +
                    "\", conflict referenced column name \"" +
                    ex.ref +
                    "\" in several join columns"
            )
        } catch (ex: ForeignKeyConflict) {
            throw ModelException(
                "Illegal property \"" +
                    prop +
                    "\", conflict columns \"" +
                    ex.columnName1 +
                    "\" and \"" +
                    ex.columnName2 +
                    "\", their attribute `foreignKey` is different"
            )
        }
        if (definition != null) {
            return definition
        }
        val targetIdColumn: SingleColumn? =
            if (columns == null || columns.size == 1) {
                prop.targetType!!.idProp!!.getStorage<SingleColumn>(strategy)
            } else {
                null
            }
        return SingleColumn(
            strategy.namingStrategy.foreignKeyColumnName(prop),
            if (columns != null) {
                columns[0].isForeignKey
            } else {
                isForeignKey(prop, false, ForeignKeyType.AUTO, strategy.foreignKeyStrategy)
            },
            targetIdColumn?.sqlElementType,
            targetIdColumn?.sqlType
        )
    }

    private fun middleTable(
        prop: ImmutableProp,
        strategy: MetadataStrategy,
        force: Boolean
    ): MiddleTable? {
        val joinTable = prop.getAnnotation(JoinTable::class.java)
        if (joinTable == null && !force) {
            return null
        }
        val joinColumns: Array<JoinColumnObj>?
        val inverseJoinColumns: Array<JoinColumnObj>?
        if (joinTable != null) {
            if (joinTable.joinColumnName.isNotEmpty() && joinTable.joinColumns.isNotEmpty()) {
                throw ModelException(
                    "Illegal property \"" +
                        prop +
                        "\", `joinColumnName` and `joinColumns` of `@" +
                        JoinTable::class.java.name +
                        "` cannot be specified at the same time"
                )
            }
            if (joinTable.inverseJoinColumnName.isNotEmpty() && joinTable.inverseJoinColumns.isNotEmpty()) {
                throw ModelException(
                    "Illegal property \"" +
                        prop +
                        "\", `inverseJoinColumnName` and `inverseJoinColumns` of `@" +
                        JoinTable::class.java.name +
                        "` cannot be specified at the same time"
                )
            }
            joinColumns = JoinColumnObj.array(prop, true, joinTable.joinColumnName, strategy)
                ?: JoinColumnObj.array(prop, true, joinTable.joinColumns, strategy)
            inverseJoinColumns = JoinColumnObj.array(prop, false, joinTable.inverseJoinColumnName, strategy)
                ?: JoinColumnObj.array(prop, false, joinTable.inverseJoinColumns, strategy)
        } else {
            joinColumns = null
            inverseJoinColumns = null
        }
        var definition: ColumnDefinition? = null
        var targetDefinition: ColumnDefinition? = null
        var leftParsed = false
        try {
            definition = joinDefinition(
                joinColumns,
                prop.declaringType,
                strategy
            )
            leftParsed = true
            targetDefinition = joinDefinition(
                inverseJoinColumns,
                prop.targetType!!,
                strategy
            )
        } catch (ex: IllegalJoinColumnCount) {
            throw ModelException(
                "Illegal property \"" +
                    prop +
                    "\", there are " +
                    ex.actual +
                    " `" +
                    (if (leftParsed) "inverseColumn(s)" else "joinColumn(s)") +
                    "`, but the id property \"" +
                    (if (leftParsed) prop.targetType!!.idProp else prop.declaringType.idProp) +
                    "\" has " +
                    ex.expect +
                    " column(s)"
            )
        } catch (ex: NoReference) {
            throw ModelException(
                "Illegal property \"" +
                    prop +
                    "\", the `inverseJoinColumns` of `" +
                    (if (leftParsed) "inverseJoinColumns" else "joinColumns") +
                    "` must be specified when multiple `" +
                    (if (leftParsed) "inverseJoinColumns" else "joinColumns") +
                    "` are used"
            )
        } catch (ex: ReferenceNothing) {
            throw ModelException(
                "Illegal property \"" +
                    prop +
                    "\", the `referencedColumnName` \"" +
                    ex.ref +
                    "\" of `" +
                    (if (leftParsed) "inverseJoinColumns" else "joinColumns") +
                    "` is illegal"
            )
        } catch (ex: SourceConflict) {
            throw ModelException(
                "Illegal property \"" +
                    prop +
                    "\", conflict column name \"" +
                    ex.name +
                    "\" in several " +
                    (if (leftParsed) "inverseJoinColumns" else "joinColumns")
            )
        } catch (ex: TargetConflict) {
            throw ModelException(
                "Illegal property \"" +
                    prop +
                    "\", conflict referenced column name \"" +
                    ex.ref +
                    "\" in several " +
                    (if (leftParsed) "inverseJoinColumns" else "joinColumns")
            )
        } catch (ex: ForeignKeyConflict) {
            throw ModelException(
                "Illegal property \"" +
                    prop +
                    "\", conflict columns \"" +
                    ex.columnName1 +
                    "\" and \"" +
                    ex.columnName2 +
                    "\" in " +
                    (if (leftParsed) "inverseJoinColumns" else "joinColumns") +
                    ", their attribute `foreignKey` is different"
            )
        }
        val rawSchema = if (joinTable != null) joinTable.schema else ""
        val schema: String? = if (rawSchema.isEmpty()) {
            strategy.schemaStrategy.middleTableSchema(prop)
        } else {
            strategy.metaStringResolver.resolve(rawSchema)
        }

        val rawTableName = if (joinTable != null) joinTable.name else ""
        val tableName = if (rawTableName.isEmpty()) {
            strategy.namingStrategy.middleTableName(prop)
        } else {
            Utils.resolveMetaString(rawTableName, strategy.metaStringResolver)
        }

        val resolvedName = if (schema == null || schema.isEmpty()) tableName else "$schema.$tableName"

        val sourceIdColumn: SingleColumn? =
            if (joinColumns == null || joinColumns.size == 1) {
                prop.declaringType.idProp!!.getStorage<SingleColumn>(strategy)
            } else {
                null
            }
        val targetIdColumn: SingleColumn? =
            if (inverseJoinColumns == null || inverseJoinColumns.size == 1) {
                prop.targetType!!.idProp!!.getStorage<SingleColumn>(strategy)
            } else {
                null
            }
        val finalDefinition: ColumnDefinition = definition ?: SingleColumn(
            strategy.namingStrategy.middleTableBackRefColumnName(prop),
            if (joinColumns != null) {
                joinColumns[0].isForeignKey
            } else {
                isForeignKey(prop, true, ForeignKeyType.AUTO, strategy.foreignKeyStrategy)
            },
            sourceIdColumn?.sqlElementType,
            sourceIdColumn?.sqlType
        )
        val finalTargetDefinition: ColumnDefinition = targetDefinition ?: SingleColumn(
            strategy.namingStrategy.middleTableTargetRefColumnName(prop),
            if (inverseJoinColumns != null) {
                inverseJoinColumns[0].isForeignKey
            } else {
                isForeignKey(prop, false, ForeignKeyType.AUTO, strategy.foreignKeyStrategy)
            },
            targetIdColumn?.sqlElementType,
            targetIdColumn?.sqlType
        )
        val readonly = joinTable != null && joinTable.readonly
        val logicalDeletedInfo = LogicalDeletedInfo.of(prop)
        val filterInfo = JoinTableFilterInfo.of(prop)
        if (joinTable != null &&
            joinTable.deletedWhenEndpointIsLogicallyDeleted &&
            logicalDeletedInfo != null
        ) {
            throw ModelException(
                "Illegal property \"" +
                    prop +
                    "\", the \"logicalDeletedFilter\" of \"@" +
                    JoinTable::class.java +
                    "\" has already been configured so that \"deletedWhenEndpointIsLogicallyDeleted\" cannot be true"
            )
        }
        if (!readonly && filterInfo != null && filterInfo.values.size > 1) {
            throw ModelException(
                "Illegal property \"" +
                    prop +
                    "\", the \"values\" of \"@" +
                    JoinTable.JoinTableFilter::class.java.name +
                    "\" has multiple values so that the \"readonly\" of \"" +
                    JoinTable::class.java.name +
                    "\" must be true"
            )
        }
        return MiddleTable(
            resolvedName,
            finalDefinition,
            finalTargetDefinition,
            readonly,
            joinTable != null && joinTable.preventDeletionBySource,
            joinTable != null && joinTable.preventDeletionByTarget,
            joinTable != null && joinTable.cascadeDeletedBySource,
            joinTable != null && joinTable.cascadeDeletedByTarget,
            joinTable != null && joinTable.deletedWhenEndpointIsLogicallyDeleted,
            logicalDeletedInfo,
            filterInfo
        )
    }

    private fun joinDefinition(
        joinColumns: Array<JoinColumnObj>?,
        targetType: ImmutableType,
        strategy: MetadataStrategy
    ): ColumnDefinition? {
        if (joinColumns == null || joinColumns.isEmpty()) {
            val definition = targetType.idProp!!.getStorage<ColumnDefinition>(strategy)!!
            if (definition.size() == 1) {
                return null
            }
            throw IllegalJoinColumnCount(definition.size(), 0)
        }
        var firstJoinColumn: JoinColumnObj? = null
        for (joinColumn in joinColumns) {
            val first = firstJoinColumn
            if (first == null) {
                firstJoinColumn = joinColumn
            } else if (first.isForeignKey != joinColumn.isForeignKey) {
                throw ForeignKeyConflict(first.name, joinColumn.name)
            }
        }
        val targetIdDefinition = targetType.idProp!!.getStorage<ColumnDefinition>(strategy)!!
        if (joinColumns.size != targetIdDefinition.size()) {
            throw IllegalJoinColumnCount(targetIdDefinition.size(), joinColumns.size)
        }
        if (joinColumns.size == 1) {
            val ref = joinColumns[0].referencedColumnName
            if (ref.isNotEmpty() &&
                targetIdDefinition.indexByComparableIdentifier(ref) == -1
            ) {
                throw ReferenceNothing(ref)
            }
            if (joinColumns[0].name.isEmpty()) {
                return null
            }
            val targetIdColumn: SingleColumn? =
                targetType.idProp!!.getStorage<SingleColumn>(strategy)
            return SingleColumn(
                joinColumns[0].name,
                joinColumns[0].isForeignKey,
                targetIdColumn?.sqlElementType,
                targetIdColumn?.sqlType
            )
        }
        val columnMap = HashMap<String, String>()
        for (joinColumn in joinColumns) {
            val ref = joinColumn.referencedColumnName
            if (ref.isEmpty()) {
                throw NoReference()
            }
            val comparableRef = DatabaseIdentifiers.comparableIdentifier(ref)
            if (targetIdDefinition.indexByComparableIdentifier(ref) == -1) {
                throw ReferenceNothing(ref)
            }
            if (columnMap.put(comparableRef, joinColumn.name) != null) {
                throw TargetConflict(ref)
            }
        }
        val referencedColumnMap = LinkedHashMap<String, String>()
        val sourceColumnNames = HashSet<String>()
        for (targetColumnName in targetIdDefinition) {
            val name = columnMap[DatabaseIdentifiers.comparableIdentifier(targetColumnName)]!!
            if (!sourceColumnNames.add(DatabaseIdentifiers.comparableIdentifier(name))) {
                throw SourceConflict(name)
            }
            referencedColumnMap[name] = targetColumnName
        }
        return MultipleJoinColumns(
            referencedColumnMap,
            targetType.idProp!!.isEmbedded(EmbeddedLevel.SCALAR),
            joinColumns[0].isForeignKey
        )
    }

    private fun isForeignKey(
        prop: ImmutableProp,
        backRef: Boolean,
        foreignKeyType: ForeignKeyType,
        strategy: ForeignKeyStrategy
    ): Boolean =
        when (foreignKeyType) {
            ForeignKeyType.REAL -> {
                if (strategy == ForeignKeyStrategy.FORCED_FAKE) {
                    throw ModelException(
                        "Illegal property \"" +
                            prop +
                            "\", the `foreignKeyType` of any @JoinColumn " +
                            "cannot be `REAL` because this current database dialect " +
                            "does not support foreign key constraint"
                    )
                }
                if (!backRef && prop.isRemote) {
                    throw ModelException(
                        "Illegal property \"" +
                            prop +
                            "\", the `foreignKeyType` of the @JoinColumn pointing to target type " +
                            "cannot be `REAL` because this property is remote association across microservices"
                    )
                }
                true
            }
            ForeignKeyType.FAKE -> false
            else -> strategy == ForeignKeyStrategy.REAL && (backRef || !prop.isRemote)
        }

    private class JoinColumnObj(
        val name: String,
        val referencedColumnName: String,
        val isForeignKey: Boolean
    ) {

        companion object {

            fun array(
                prop: ImmutableProp,
                backRef: Boolean,
                name: String,
                strategy: MetadataStrategy
            ): Array<JoinColumnObj>? {
                if (name.isEmpty()) {
                    return null
                }
                return arrayOf(
                    JoinColumnObj(
                        Utils.resolveMetaString(name, strategy.metaStringResolver),
                        "",
                        isForeignKey(prop, backRef, ForeignKeyType.AUTO, strategy.foreignKeyStrategy)
                    )
                )
            }

            fun array(
                prop: ImmutableProp,
                backRef: Boolean,
                joinColumn: JoinColumn?,
                strategy: MetadataStrategy
            ): Array<JoinColumnObj>? {
                if (joinColumn == null) {
                    return null
                }
                return arrayOf(
                    JoinColumnObj(
                        Utils.resolveMetaString(joinColumn.name, strategy.metaStringResolver),
                        Utils.resolveMetaString(joinColumn.referencedColumnName, strategy.metaStringResolver),
                        isForeignKey(prop, backRef, joinColumn.foreignKeyType, strategy.foreignKeyStrategy)
                    )
                )
            }

            fun array(
                prop: ImmutableProp,
                backRef: Boolean,
                arr: Array<JoinColumn>,
                strategy: MetadataStrategy
            ): Array<JoinColumnObj>? {
                if (arr.isEmpty()) {
                    return null
                }
                return arr.map {
                    JoinColumnObj(
                        Utils.resolveMetaString(it.name, strategy.metaStringResolver),
                        Utils.resolveMetaString(it.referencedColumnName, strategy.metaStringResolver),
                        isForeignKey(prop, backRef, it.foreignKeyType, strategy.foreignKeyStrategy)
                    )
                }.toTypedArray()
            }
        }
    }

    private class IllegalJoinColumnCount(
        val expect: Int,
        val actual: Int
    ) : Exception()

    private class NoReference : Exception()

    private class ReferenceNothing(
        val ref: String
    ) : Exception()

    private class TargetConflict(
        val ref: String
    ) : Exception()

    private class SourceConflict(
        val name: String
    ) : Exception()

    private class ForeignKeyConflict(
        val columnName1: String,
        val columnName2: String
    ) : Exception()

    private class SqlTypeResult(
        val elementType: String?,
        val type: String?
    ) {

        companion object {
            val NIL = SqlTypeResult(null, null)
        }
    }
}
