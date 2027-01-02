package org.babyfish.jimmer.sql.runtime

import org.babyfish.jimmer.lang.Ref
import org.babyfish.jimmer.meta.ImmutableProp
import org.babyfish.jimmer.meta.ImmutableType
import org.babyfish.jimmer.meta.InheritanceInfo
import org.babyfish.jimmer.meta.LogicalDeletedInfo
import org.babyfish.jimmer.meta.TargetLevel
import org.babyfish.jimmer.sql.DatabaseValidationIgnore
import org.babyfish.jimmer.sql.InheritanceType
import org.babyfish.jimmer.sql.association.meta.AssociationType
import org.babyfish.jimmer.sql.ast.tuple.Tuple2
import org.babyfish.jimmer.sql.ast.tuple.Tuple3
import org.babyfish.jimmer.sql.exception.DatabaseValidationException
import org.babyfish.jimmer.sql.meta.ColumnDefinition
import org.babyfish.jimmer.sql.meta.JoinTableFilterInfo
import org.babyfish.jimmer.sql.meta.MetadataStrategy
import org.babyfish.jimmer.sql.meta.MiddleTable
import org.babyfish.jimmer.sql.meta.MultipleJoinColumns
import org.babyfish.jimmer.sql.meta.SingleColumn
import org.babyfish.jimmer.sql.meta.Storage
import org.babyfish.jimmer.sql.meta.impl.DatabaseIdentifiers
import java.sql.Connection
import java.sql.DatabaseMetaData
import java.sql.ResultSet
import java.sql.SQLException
import java.util.ArrayList
import java.util.Collections
import java.util.HashMap
import java.util.HashSet
import java.util.LinkedHashMap
import java.util.LinkedHashSet
import java.util.function.Consumer
import java.util.function.Predicate
import java.util.stream.Collectors

open class DatabaseValidators private constructor(
    private val entityManager: EntityManager,
    private val microServiceName: String,
    private val defaultDissociationActionCheckable: Boolean,
    private val strategy: MetadataStrategy,
    predicate: Predicate<ImmutableType>?,
    private val con: Connection
) {

    private val predicate: Predicate<ImmutableType> =
        predicate ?: Predicate { type -> !type.javaClass.isAnnotationPresent(DatabaseValidationIgnore::class.java) }

    private val items: MutableList<DatabaseValidationException.Item> = ArrayList()

    private val tableRefMap: MutableMap<ImmutableType, Ref<Table>> = HashMap()

    private val middleTableRefMap: MutableMap<ImmutableProp, Ref<Table>> = HashMap()

    @Throws(SQLException::class)
    private fun validate(): DatabaseValidationException? {
        for (type in entityManager.getAllTypes(microServiceName)) {
            if (type.isEntity && type !is AssociationType && predicate.test(type)) {
                validateSelf(type)
            }
        }
        for (type in entityManager.getAllTypes(microServiceName)) {
            if (type.isEntity && type !is AssociationType && predicate.test(type)) {
                validateForeignKey(type)
            }
        }
        if (items.isNotEmpty()) {
            return DatabaseValidationException(items)
        }
        return null
    }

    @Throws(SQLException::class)
    private fun validateSelf(type: ImmutableType) {
        val table = tableOf(type) ?: return
        if (type !is AssociationType && type.idProp.getAnnotation(DatabaseValidationIgnore::class.java) == null) {
            val idColumnDefinition = type.idProp.getStorage<ColumnDefinition>(strategy)!!
            val idColumnNames = LinkedHashSet<String>((idColumnDefinition.size() * 4 + 2) / 3)
            for (i in 0 until idColumnDefinition.size()) {
                idColumnNames.add(
                    DatabaseIdentifiers.comparableIdentifier(idColumnDefinition.name(i))
                )
            }
            if (idColumnNames != table.primaryKeyColumns) {
                items.add(
                    DatabaseValidationException.Item(
                        type,
                        null,
                        "Expected primary key columns are " +
                            type.idProp.getStorage<ColumnDefinition>(strategy)!!.toColumnNames() +
                            ", but actual primary key columns are " +
                            table.primaryKeyColumns
                    )
                )
            }
        }
        validateDiscriminatorProp(type, table)
        for (prop in type.props.values) {
            if (prop.getAnnotation(DatabaseValidationIgnore::class.java) != null) {
                continue
            }
            if (!isPropStoredByTable(type, prop)) {
                continue
            }
            val storage: Storage? = prop.getStorage(strategy)
            if (storage is ColumnDefinition) {
                for (i in 0 until storage.size()) {
                    val column = table.columnMap[
                        DatabaseIdentifiers.comparableIdentifier(storage.name(i))
                    ]
                    if (column == null) {
                        items.add(
                            DatabaseValidationException.Item(
                                type,
                                prop,
                                "There is no column \"" +
                                    storage.name(i) +
                                    "\" in table \"" +
                                    table +
                                    "\""
                            )
                        )
                    }
                }
            }
            if (storage is SingleColumn) {
                val column = table.columnMap[
                    DatabaseIdentifiers.comparableIdentifier(storage.name)
                ]
                if (column != null && (!prop.isAssociation(TargetLevel.ENTITY) || prop.isTargetForeignKeyReal(strategy))) {
                    val nullable = isNullableInDatabase(type, prop)
                    if (nullable != column.nullable) {
                        items.add(
                            DatabaseValidationException.Item(
                                type,
                                prop,
                                "The property is " +
                                    (if (nullable) "nullable" else "nonnull(include inputNotNull)") +
                                    ", but the database column \"" +
                                    storage.name +
                                    "\" in table \"" +
                                    table +
                                    "\" is " +
                                    (if (column.nullable) "nullable" else "nonnull")
                            )
                        )
                    }
                }
            }
        }
    }

    private fun validateDiscriminatorProp(type: ImmutableType, table: Table) {
        val inheritanceInfo = type.inheritanceInfo
        if (inheritanceInfo == null || inheritanceInfo.rootType !== type) {
            return
        }
        val discriminatorProp = inheritanceInfo.discriminatorProp
        val discriminatorColumn = discriminatorProp.getStorage<SingleColumn>(strategy)!!
        val column = table.columnMap[
            DatabaseIdentifiers.comparableIdentifier(discriminatorColumn.name)
        ]
        if (column == null) {
            items.add(
                DatabaseValidationException.Item(
                    type,
                    discriminatorProp,
                    "There is no discriminator column \"" +
                        discriminatorColumn.name +
                        "\" in table \"" +
                        table +
                        "\""
                )
            )
        } else if (column.nullable != discriminatorProp.isNullable) {
            items.add(
                DatabaseValidationException.Item(
                    type,
                    discriminatorProp,
                    "The discriminator column \"" +
                        discriminatorColumn.name +
                        "\" in table \"" +
                        table +
                        "\" is " +
                        (if (column.nullable) "nullable" else "nonnull") +
                        ", but the mapping declares it as " +
                        (if (discriminatorProp.isNullable) "nullable" else "nonnull")
                )
            )
        }
    }

    private fun isPropStoredByTable(type: ImmutableType, prop: ImmutableProp): Boolean {
        val inheritanceInfo = type.inheritanceInfo
        if (inheritanceInfo == null ||
            inheritanceInfo.strategy != InheritanceType.JOINED ||
            inheritanceInfo.rootType === type
        ) {
            return true
        }
        return inheritanceInfo.isPropAvailableInTable(prop.toOriginal(), type)
    }

    private fun isNullableInDatabase(type: ImmutableType, prop: ImmutableProp): Boolean {
        val inheritanceInfo = type.inheritanceInfo
        if (inheritanceInfo != null &&
            inheritanceInfo.strategy == InheritanceType.SINGLE_TABLE &&
            prop.toOriginal().declaringType !== inheritanceInfo.rootType
        ) {
            return true
        }
        return prop.isNullable && !prop.isInputNotNull
    }

    @Throws(SQLException::class)
    private fun validateForeignKey(type: ImmutableType) {
        val table = tableOf(type) ?: return
        for (prop in type.props.values) {
            if (!prop.isAssociation(TargetLevel.PERSISTENT) ||
                prop.getAnnotation(DatabaseValidationIgnore::class.java) != null ||
                !isPropStoredByTable(type, prop) ||
                !predicate.test(prop.targetType!!)
            ) {
                continue
            }
            val ctx = ForeignKeyContext(this, type, prop)
            val storage: Storage? = prop.getStorage(strategy)
            if (storage is MiddleTable) {
                val middleTable = middleTableOf(prop)
                if (middleTable != null) {
                    val middleTableMeta = storage
                    if (middleTableMeta.columnDefinition.isForeignKey) {
                        val thisForeignKey = middleTable.getForeignKey(
                            ctx,
                            middleTableMeta.columnDefinition,
                            defaultDissociationActionCheckable
                        )
                        if (thisForeignKey != null) {
                            thisForeignKey.assertReferencedColumns(ctx, type)
                        }
                    }
                    if (middleTableMeta.targetColumnDefinition.isForeignKey) {
                        val targetForeignKey = middleTable.getForeignKey(
                            ctx,
                            middleTableMeta.targetColumnDefinition,
                            defaultDissociationActionCheckable
                        )
                        if (targetForeignKey != null) {
                            targetForeignKey.assertReferencedColumns(ctx, prop.targetType)
                        }
                    }
                    assertMiddleTablePrimaryKey(prop, middleTableMeta, middleTable)
                }
            } else if (storage != null && prop.isReference(TargetLevel.PERSISTENT)) {
                val columnDefinition = prop.getStorage<ColumnDefinition>(strategy)!!
                if (columnDefinition.isForeignKey) {
                    val foreignKey = table.getForeignKey(
                        ctx,
                        columnDefinition,
                        defaultDissociationActionCheckable
                    )
                    if (foreignKey != null) {
                        foreignKey.assertReferencedColumns(ctx, prop.targetType)
                    }
                }
            }
        }
    }

    @Throws(SQLException::class)
    private fun tableOf(type: ImmutableType): Table? {
        val tableRef = tableRefMap[type] ?: run {
            val ref: Ref<Table>
            val tables = tablesOf(type.getTableName(strategy))
            if (tables.isEmpty()) {
                items.add(
                    DatabaseValidationException.Item(
                        type,
                        null,
                        "There is no table \"" +
                            DatabaseIdentifiers.rawIdentifier(type.getTableName(strategy)) +
                            "\""
                    )
                )
                ref = Ref.empty()
            } else if (tables.size > 1) {
                items.add(
                    DatabaseValidationException.Item(
                        type,
                        null,
                        "Too many matched tables: " + tables +
                            ", please try configure `setDatabaseValidationCatalog` " +
                            "or `setDatabaseValidationSchema`"
                    )
                )
                ref = Ref.empty()
            } else {
                var table = tables.iterator().next()
                table = Table(table, columnsOf(table), primaryKeyColumns(table))
                ref = Ref.of(table)
            }
            tableRefMap[type] = ref
            ref
        }
        return tableRef.value
    }

    @Throws(SQLException::class)
    private fun middleTableOf(prop: ImmutableProp): Table? {
        val tableRef = middleTableRefMap[prop] ?: run {
            val ref: Ref<Table>
            val storage: Storage? = prop.getStorage(strategy)
            if (storage is MiddleTable) {
                val tables = tablesOf(storage.tableName)
                if (tables.isEmpty()) {
                    items.add(
                        DatabaseValidationException.Item(
                            prop.declaringType,
                            prop,
                            "There is no table \"" +
                                storage.tableName +
                                "\""
                        )
                    )
                    ref = Ref.empty()
                } else if (tables.size > 1) {
                    items.add(
                        DatabaseValidationException.Item(
                            prop.declaringType,
                            prop,
                            "Too many matched tables: " + tables
                        )
                    )
                    ref = Ref.empty()
                } else {
                    var table = tables.iterator().next()
                    table = Table(
                        table,
                        columnsOf(table),
                        primaryKeyColumns(table)
                    )
                    ref = Ref.of(table)
                }
            } else {
                ref = Ref.empty()
            }
            middleTableRefMap[prop] = ref
            ref
        }
        return tableRef.value
    }

    @Throws(SQLException::class)
    private fun tablesOf(table: String): Set<Table> {
        val parts = splitTableName(table)
        val size = parts.size
        val tableName = parts[size - 1]
        var schemaName: String? = if (size > 1) parts[size - 2] else null
        var catalogName: String? = if (size > 2) parts.subList(0, size - 2).joinToString(".") else null
        var catalogOnly = false
        if (size == 2) {
            val metadata = con.metaData
            if (metadata.supportsCatalogsInTableDefinitions() && !metadata.supportsSchemasInTableDefinitions()) {
                // MariaDB reports catalog support even when configured to use schema metadata.
                // Both MariaDB and MySQL use one of these arguments and ignore the other.
                catalogName = schemaName
                catalogOnly = true
            }
        }
        return tablesOf(
            required(catalogName, con.catalog),
            required(schemaName, con.schema),
            tableName,
            if (catalogOnly) schemaName else null
        )
    }

    private fun splitTableName(table: String): List<String> {
        val parts = ArrayList<String>()
        val part = StringBuilder()
        var quote = '\u0000'
        var i = 0
        while (i < table.length) {
            val c = table[i]
            if (quote != '\u0000') {
                if (c == quote) {
                    if (i + 1 < table.length && table[i + 1] == quote) {
                        part.append(c)
                        i++
                    } else {
                        quote = '\u0000'
                    }
                } else {
                    part.append(c)
                }
            } else if (c == '`' || c == '"' || c == '[') {
                quote = if (c == '[') ']' else c
            } else if (c == '.') {
                parts.add(part.toString())
                part.setLength(0)
            } else {
                part.append(c)
            }
            i++
        }
        if (quote != '\u0000') {
            throw IllegalArgumentException("Unclosed quoted identifier in table name: $table")
        }
        parts.add(part.toString())
        return parts
    }

    private fun required(value: String?, defaultValue: String?): String? {
        if (value == null || value.isEmpty() || "null" == value) {
            return defaultValue
        }
        return value
    }

    @Throws(SQLException::class)
    private fun tablesOf(
        catalogName: String?,
        schemaName: String?,
        tableName: String?,
        databaseName: String?
    ): Set<Table> {
        val tuples = LinkedHashSet<Tuple3<String?, String?, String?>>()
        TableNameCollector(
            arrayOf(catalogName, schemaName, tableName),
            Consumer { arr -> tuples.add(Tuple3(arr[0], arr[1], arr[2])) }
        ).emit()
        for (tuple in tuples) {
            val tables = tablesOf0(tuple._1, tuple._2, tuple._3, databaseName)
            if (tables.isNotEmpty()) {
                return tables
            }
        }
        return Collections.emptySet()
    }

    @Throws(SQLException::class)
    private fun tablesOf0(
        catalogName: String?,
        schemaName: String?,
        tableName: String?,
        databaseName: String?
    ): Set<Table> {
        val tables = LinkedHashSet<Table>()
        con.metaData.getTables(
            catalogName,
            schemaName,
            tableName,
            null
        ).use { rs ->
            while (rs.next()) {
                tables.add(
                    Table(
                        rs.getString("TABLE_CAT"),
                        rs.getString("TABLE_SCHEM"),
                        rs.getString("TABLE_NAME")
                    )
                )
            }
        }
        return tables
            .stream()
            .filter { it.name!!.equals(tableName, ignoreCase = true) }
            .filter {
                if (databaseName == null) {
                    true
                } else {
                    val schema = it.schema
                    val database = if (schema == null || schema.isEmpty()) it.catalog else schema
                    databaseName.equals(database, ignoreCase = true)
                }
            }
            .collect(Collectors.toSet())
    }

    @Throws(SQLException::class)
    private fun columnsOf(table: Table): Map<String, Column> {
        val columnMap = HashMap<String, Column>()
        con.metaData.getColumns(
            table.catalog,
            table.schema,
            table.name,
            null
        ).use { rs ->
            while (rs.next()) {
                val column = Column(
                    table,
                    rs.getString("COLUMN_NAME").uppercase(),
                    rs.getInt("NULLABLE") == DatabaseMetaData.columnNullable
                )
                columnMap[column.name.uppercase()] = column
            }
        }
        return columnMap
    }

    @Throws(SQLException::class)
    private fun primaryKeyColumns(table: Table): Set<String> {
        val columnNames = HashSet<String>()
        con.metaData.getPrimaryKeys(
            table.catalog,
            table.schema,
            table.name
        ).use { rs ->
            while (rs.next()) {
                columnNames.add(
                    rs.getString("COLUMN_NAME").uppercase()
                )
            }
        }
        return columnNames
    }

    @Throws(SQLException::class)
    private fun foreignKeys(table: Table): Map<Set<String?>, ForeignKey> {
        val map = HashMap<Tuple2<String, Table>, MutableMap<String?, String?>>()
        con.metaData.getImportedKeys(
            table.catalog,
            table.schema,
            table.name
        ).use { rs ->
            while (rs.next()) {
                val constraintName = rs.getString("FK_NAME").uppercase()
                val referencedTable = tablesOf(
                    upper(rs.getString("PKTABLE_CAT")),
                    upper(rs.getString("PKTABLE_SCHEM")),
                    rs.getString("PKTABLE_NAME").uppercase(),
                    null
                ).iterator().next()
                val columnName = upper(rs.getString("FKCOLUMN_NAME"))
                val referencedColumnName = upper(rs.getString("PKCOLUMN_NAME"))
                val key = Tuple2(constraintName, referencedTable)
                var subMap = map[key]
                if (subMap == null) {
                    subMap = LinkedHashMap()
                    map[key] = subMap
                }
                subMap[columnName] = referencedColumnName
            }
        }
        if (map.isEmpty()) {
            return Collections.emptyMap()
        }
        val foreignKeyMap = HashMap<Set<String?>, ForeignKey>()
        for ((key, subMap) in map) {
            val constraintName = key._1
            val referencedTable = key._2
            val columnNames = subMap.keys
            val referencedColumnNames = subMap.values
            val foreignKey = ForeignKey(
                constraintName,
                columnNames,
                referencedTable,
                LinkedHashSet(referencedColumnNames)
            )
            foreignKeyMap[columnNames] = foreignKey
        }
        return foreignKeyMap
    }

    private fun assertMiddleTablePrimaryKey(prop: ImmutableProp, meta: MiddleTable, table: Table) {

        val unmanagedColumnNames = LinkedHashSet<String?>()

        val cd = meta.columnDefinition
        for (i in cd.size() - 1 downTo 0) {
            if (!table.primaryKeyColumns.contains(DatabaseIdentifiers.comparableIdentifier(cd.name(i)))) {
                unmanagedColumnNames.add(cd.name(i))
            }
        }

        val tcd = meta.targetColumnDefinition
        for (i in tcd.size() - 1 downTo 0) {
            if (!table.primaryKeyColumns.contains(DatabaseIdentifiers.comparableIdentifier(tcd.name(i)))) {
                unmanagedColumnNames.add(tcd.name(i))
            }
        }

        val ldi: LogicalDeletedInfo? = meta.logicalDeletedInfo
        if (ldi != null) {
            val ldiColumnName = ldi.columnName
            if (!table.primaryKeyColumns.contains(
                    if (ldiColumnName == null) null else DatabaseIdentifiers.comparableIdentifier(ldiColumnName)
                )
            ) {
                unmanagedColumnNames.add(ldiColumnName)
            }
        }

        val fi: JoinTableFilterInfo? = meta.filterInfo
        if (fi != null) {
            val fiColumnName: String? = fi.columnName
            if (!table.primaryKeyColumns.contains(
                    if (fiColumnName == null) null else DatabaseIdentifiers.comparableIdentifier(fiColumnName)
                )
            ) {
                unmanagedColumnNames.add(fiColumnName)
            }
        }

        for (unmanagedColumnName in unmanagedColumnNames) {
            items.add(
                DatabaseValidationException.Item(
                    prop.declaringType,
                    prop,
                    "The primary key of middle table must contain all columns, " +
                        "but column \"" +
                        unmanagedColumnName +
                        "\" of table \"" +
                        meta.tableName +
                        "\" is not part of the primary key"
                )
            )
        }
    }

    private fun upper(text: String?): String? =
        if (text == null) null else text.uppercase()

    private class Table(
        val catalog: String?,
        val schema: String?,
        val name: String?,
        val columnMap: Map<String, Column> = Collections.emptyMap(),
        val primaryKeyColumns: Set<String> = Collections.emptySet()
    ) {

        private var _foreignKeyMap: Map<Set<String?>, ForeignKey>? = null

        constructor(
            base: Table,
            columnMap: Map<String, Column>,
            primaryKeyColumns: Set<String>
        ) : this(base.catalog, base.schema, base.name, columnMap, primaryKeyColumns)

        @Throws(SQLException::class)
        fun getForeignKey(
            ctx: ForeignKeyContext,
            columnDefinition: ColumnDefinition,
            defaultDissociationActionCheckable: Boolean
        ): ForeignKey? {
            val foreignKey: ForeignKey?
            if (columnDefinition is MultipleJoinColumns) {
                val columnNames = LinkedHashSet<String>()
                for (i in 0 until columnDefinition.size()) {
                    columnNames.add(columnDefinition.name(i).uppercase())
                }
                foreignKey = getForeignKeyMap(ctx)[columnNames]
            } else {
                foreignKey = getForeignKeyMap(ctx)[
                    Collections.singleton(
                        (columnDefinition as SingleColumn).name.uppercase()
                    )
                ]
            }
            if (columnDefinition.isForeignKey && foreignKey == null) {
                ctx.databaseValidators.items.add(
                    DatabaseValidationException.Item(
                        ctx.type,
                        ctx.prop,
                        "No foreign key constraint for columns: " + columnDefinition.toColumnNames() +
                            ". If this column(s) is(are) a real foreign key, " +
                            "please add foreign key constraint in database" +
                            "; If this column is a fake foreign key, " +
                            "please use `@JoinColumn(foreignKey = false, ...)`"
                    )
                )
            }
            if (!defaultDissociationActionCheckable && !columnDefinition.isForeignKey && foreignKey != null) {
                ctx.databaseValidators.items.add(
                    DatabaseValidationException.Item(
                        ctx.type,
                        ctx.prop,
                        "Unnecessary foreign key constraint for columns: " + columnDefinition.toColumnNames() +
                            ". If this column(s) is(are) a fake foreign key, " +
                            "please remove foreign key constraint in database" +
                            "; If this column is a real foreign key, " +
                            "please use `@JoinColumn(foreignKey = true, ...)`"
                    )
                )
            }
            return foreignKey
        }

        override fun hashCode(): Int = java.util.Objects.hash(catalog, schema, name)

        override fun equals(other: Any?): Boolean {
            if (this === other) return true
            if (other == null || javaClass != other.javaClass) return false
            val table = other as Table
            return catalog!!.equals(table.catalog) &&
                schema!!.equals(table.schema) &&
                name!!.equals(table.name)
        }

        override fun toString(): String = "$catalog.$schema.$name"

        @Throws(SQLException::class)
        private fun getForeignKeyMap(ctx: ForeignKeyContext): Map<Set<String?>, ForeignKey> {
            var map = _foreignKeyMap
            if (map == null) {
                map = ctx.databaseValidators.foreignKeys(this)
                _foreignKeyMap = map
            }
            return map
        }
    }

    private class Column(
        val table: Table,
        name: String,
        val nullable: Boolean
    ) {

        val name: String = name.uppercase()
    }

    private class ForeignKey(
        val constraintName: String,
        val columnNames: Set<String?>,
        val referencedTable: Table,
        val referenceColumnNames: Set<String?>
    ) {

        fun assertReferencedColumns(
            ctx: ForeignKeyContext,
            referencedType: ImmutableType
        ) {
            val idColumnNames = referencedType
                .idProp
                .getStorage<ColumnDefinition>(ctx.databaseValidators.strategy)!!
                .toColumnNames()
            if (idColumnNames != referenceColumnNames) {
                ctx.databaseValidators.items.add(
                    DatabaseValidationException.Item(
                        ctx.type,
                        ctx.prop,
                        "Illegal foreign key \"" +
                            constraintName +
                            "\", referenced column(s) is " +
                            referenceColumnNames +
                            ", but the column(s) of \"" +
                            referencedType.idProp +
                            "\" is " +
                            idColumnNames
                    )
                )
            }
        }
    }

    private class ForeignKeyContext(
        val databaseValidators: DatabaseValidators,
        val type: ImmutableType,
        val prop: ImmutableProp
    )

    private inner class TableNameCollector(
        private val originalNames: Array<String?>,
        private val emitter: Consumer<Array<String?>>
    ) {

        private val currentNames: Array<String?> = arrayOfNulls(originalNames.size)

        fun emit() {
            emit(0)
        }

        private fun emit(depth: Int) {
            val text = originalNames[depth]
            currentNames[depth] = text
            if (depth + 1 < originalNames.size) {
                emit(depth + 1)
            } else {
                emitter.accept(currentNames)
            }

            if (text != null && text.isNotEmpty()) {
                currentNames[depth] = text.uppercase()
                if (depth + 1 < originalNames.size) {
                    emit(depth + 1)
                } else {
                    emitter.accept(currentNames)
                }

                currentNames[depth] = text.lowercase()
                if (depth + 1 < originalNames.size) {
                    emit(depth + 1)
                } else {
                    emitter.accept(currentNames)
                }
            }
        }
    }

    companion object {

        @JvmStatic
        @Throws(SQLException::class)
        fun validate(
            entityManager: EntityManager,
            microServiceName: String,
            defaultDissociationActionCheckable: Boolean,
            strategy: MetadataStrategy,
            predicate: Predicate<ImmutableType>?,
            con: Connection
        ): DatabaseValidationException? =
            DatabaseValidators(
                entityManager,
                microServiceName,
                defaultDissociationActionCheckable,
                strategy,
                predicate,
                con
            ).validate()
    }
}
