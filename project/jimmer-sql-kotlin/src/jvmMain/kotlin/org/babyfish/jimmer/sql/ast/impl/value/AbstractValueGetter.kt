package org.babyfish.jimmer.sql.ast.impl.value

import org.babyfish.jimmer.lang.Ref
import org.babyfish.jimmer.meta.ImmutableProp
import org.babyfish.jimmer.meta.ImmutableType
import org.babyfish.jimmer.meta.TargetLevel
import org.babyfish.jimmer.runtime.ImmutableSpi
import org.babyfish.jimmer.sql.ScalarProviderUtils
import org.babyfish.jimmer.sql.ast.impl.AstContext
import org.babyfish.jimmer.sql.ast.impl.ExpressionImplementor
import org.babyfish.jimmer.sql.ast.impl.Variables
import org.babyfish.jimmer.sql.ast.impl.render.AbstractSqlBuilder
import org.babyfish.jimmer.sql.ast.impl.table.TableImplementor
import org.babyfish.jimmer.sql.ast.impl.table.TableUtils
import org.babyfish.jimmer.sql.ast.table.Table
import org.babyfish.jimmer.sql.ast.table.spi.TableProxy
import org.babyfish.jimmer.sql.meta.ColumnDefinition
import org.babyfish.jimmer.sql.meta.EmbeddedColumns
import org.babyfish.jimmer.sql.meta.MiddleTable
import org.babyfish.jimmer.sql.meta.MultipleJoinColumns
import org.babyfish.jimmer.sql.meta.SingleColumn
import org.babyfish.jimmer.sql.meta.Storage
import org.babyfish.jimmer.sql.runtime.JSqlClientImplementor
import org.babyfish.jimmer.sql.runtime.ScalarProvider
import java.util.ArrayList
import java.util.Collections
import java.util.function.Supplier

@Suppress("UNCHECKED_CAST")
abstract class AbstractValueGetter : ValueGetter, GetterMetadata {

    private val sqlClient: JSqlClientImplementor

    private val valuePropValue: ImmutableProp?

    @JvmField
    val javaType: Class<*>?

    private val scalarProvider: ScalarProvider<Any, Any>?

    private var sqlTypeNameValue: String? = null

    override val sqlTypeName: String?
        get() = sqlTypeNameValue

    constructor(sqlClient: JSqlClientImplementor, valueProp: ImmutableProp?) {
        this.sqlClient = sqlClient
        this.valuePropValue = valueProp
        if (valueProp == null) {
            this.javaType = null
            this.scalarProvider = null
            this.sqlTypeNameValue = null
        } else {
            this.javaType = valueProp.returnClass
            this.scalarProvider = sqlClient.getScalarProvider<Any, Any>(valueProp)
            val storage: Storage? = valueProp.getStorage<Storage>(sqlClient.metadataStrategy)
            this.sqlTypeNameValue = if (storage is SingleColumn) storage.sqlType else null
        }
    }

    constructor(sqlClient: JSqlClientImplementor, expression: ExpressionImplementor<*>) {
        this.sqlClient = sqlClient
        this.valuePropValue = null
        this.javaType = expression.type
        this.scalarProvider = sqlClient.getScalarProvider<Any, Any>(expression.type as Class<Any>)
        this.sqlTypeNameValue = sqlClient.metadataStrategy.sqlTypeStrategy.sqlType(expression.type)
    }

    final override fun get(value: Any?): Any? {
        val scalarValue = getRaw(value)
        val vp = valuePropValue
        if (vp != null) {
            return Variables.process(scalarValue, vp, sqlClient)
        }
        val jt = javaType
        if (jt != null) {
            return Variables.process(scalarValue, jt, sqlClient)
        }
        return scalarValue
    }

    protected abstract fun getRaw(value: Any?): Any?

    final override fun metadata(): GetterMetadata = this

    final override val isJson: Boolean
        get() {
            val sp = scalarProvider
            return sp != null && sp.isJsonScalar()
        }

    override val hasDefaultValue: Boolean
        get() = valueProp?.hasDefaultValue() == true

    override fun hasDefaultValue(): Boolean = hasDefaultValue

    final override val defaultValue: Any?
        get() {
            val vp = valueProp ?: return null
            val ref: Ref<Any> = sqlClient.getDefaultValueRef(vp) ?: return null
            val value = ref.value
            val suppliedValue: Any? = if (value is Supplier<*>) value.get() else value
            return Variables.process(suppliedValue, vp, sqlClient)
        }

    override val sqlType: Class<*>?
        get() {
            val sp = scalarProvider
            return if (sp != null) {
                ScalarProviderUtils.getSqlType(sp, sqlClient.dialect)
            } else {
                javaType
            }
        }

    companion object {

        @JvmStatic
        fun createValueGetters(
            sqlClient: JSqlClientImplementor,
            prop: ImmutableProp,
            value: Any?
        ): List<ValueGetter> =
            createValueGetters(
                sqlClient,
                null,
                false,
                Collections.singletonList(prop),
                value
            )

        @JvmStatic
        fun createValueGetters(
            sqlClient: JSqlClientImplementor,
            table: Table<*>?,
            rawId: Boolean,
            props: List<ImmutableProp>,
            value: Any?
        ): List<ValueGetter> {
            var inverse = false
            if (table != null) {
                if (table is TableProxy<*>) {
                    inverse = table.__isInverse()
                } else {
                    inverse = (table as TableImplementor<*>).isInverse
                }
            }
            val strategy = sqlClient.metadataStrategy
            var definition: ColumnDefinition? = null
            val originalRootProp = props[0]
            var propsList = props
            var raw = rawId
            if (isDirect(sqlClient, table, propsList, raw)) {
                if (originalRootProp.isColumnDefinition) {
                    definition = originalRootProp.getStorage<ColumnDefinition>(strategy)
                } else if (propsList.size > 1) {
                    val mappedBy = originalRootProp.mappedBy
                    if (mappedBy != null) {
                        val storage = mappedBy.getStorage<Storage>(strategy)
                        if (storage is MiddleTable) {
                            definition = if (inverse) {
                                storage.targetColumnDefinition
                            } else {
                                storage.columnDefinition
                            }
                        } else if (inverse) {
                            definition = storage as ColumnDefinition?
                        }
                    } else if (originalRootProp.isMiddleTableDefinition) {
                        val middleTable = originalRootProp.getStorage<MiddleTable>(strategy)!!
                        definition = if (inverse) {
                            middleTable.columnDefinition
                        } else {
                            middleTable.targetColumnDefinition
                        }
                    }
                    if (definition != null) {
                        propsList = propsList.subList(1, propsList.size)
                    }
                }
            }
            if (definition == null) {
                if (propsList.size > 1 && propsList[1].isColumnDefinition) {
                    definition = propsList[1].getStorage<ColumnDefinition>(strategy)
                    propsList = propsList.subList(1, propsList.size)
                    raw = false
                } else {
                    return Collections.singletonList(TransientValueGetter(sqlClient, propsList))
                }
            }
            val rootProp = propsList[0]
            val restProps: List<ImmutableProp> = if (propsList.size == 1) {
                Collections.emptyList()
            } else if (rootProp.isAssociation(TargetLevel.ENTITY)) {
                propsList.subList(2, propsList.size)
            } else {
                propsList.subList(1, propsList.size)
            }
            if (definition is MultipleJoinColumns) {
                val joinColumns = definition
                val targetIdColumns: EmbeddedColumns =
                    if (inverse) {
                        originalRootProp.declaringType.idProp!!
                            .getStorage<EmbeddedColumns>(strategy)!!
                    } else {
                        originalRootProp.targetType!!.idProp!!
                            .getStorage<EmbeddedColumns>(strategy)!!
                    }
                val size = joinColumns.size()
                val getters = ArrayList<ValueGetter>()
                for (i in 0 until size) {
                    val columnName = joinColumns.name(i)
                    val referencedColumnName = joinColumns.referencedName(i)
                    val embeddedProps = targetIdColumns.path(referencedColumnName)!!
                    if (!startsWith(embeddedProps, restProps)) {
                        continue
                    }
                    val deeperProps = embeddedProps.subList(restProps.size, embeddedProps.size)
                    if (isLoaded(value, deeperProps)) {
                        getters.add(
                            EmbeddedValueGetter(
                                sqlClient,
                                deeperProps,
                                table,
                                true,
                                raw,
                                embeddedProps[embeddedProps.size - 1],
                                rootProp,
                                columnName,
                                rootProp.isReference(TargetLevel.ENTITY)
                            )
                        )
                    }
                }
                return getters
            }
            if (definition is EmbeddedColumns) {
                val embeddedColumns = definition
                val size = embeddedColumns.size()
                val getters = ArrayList<ValueGetter>()
                for (i in 0 until size) {
                    val embeddedProps = embeddedColumns.path(i)!!
                    if (!startsWith(embeddedProps, restProps)) {
                        continue
                    }
                    val columnName = embeddedColumns.name(i)
                    val deeperProps = embeddedProps.subList(restProps.size, embeddedProps.size)
                    if (isLoaded(value, deeperProps)) {
                        getters.add(
                            EmbeddedValueGetter(
                                sqlClient,
                                deeperProps,
                                table,
                                raw,
                                false,
                                embeddedProps[embeddedProps.size - 1],
                                rootProp,
                                columnName,
                                rootProp.isReference(TargetLevel.ENTITY)
                            )
                        )
                    }
                }
                return getters
            }
            return Collections.singletonList(
                SimpleValueGetter(
                    sqlClient,
                    if (rootProp.isReference(TargetLevel.ENTITY)) {
                        rootProp.targetType!!.idProp!!
                    } else {
                        rootProp
                    },
                    rootProp,
                    table,
                    raw,
                    definition.name(0),
                    rootProp.isReference(TargetLevel.ENTITY)
                )
            )
        }

        private fun isDirect(
            sqlClient: JSqlClientImplementor,
            table: Table<*>?,
            props: List<ImmutableProp>,
            rawId: Boolean
        ): Boolean {
            if (table == null) {
                return true
            }
            val rootProp = props[0]
            if (!rootProp.isAssociation(TargetLevel.ENTITY)) {
                return true
            }
            if (props.size > 1 && !props[1].isId) {
                return false
            }
            return rawId || TableUtils.isRawIdAllowed(table, sqlClient)
        }

        private fun startsWith(
            props: List<ImmutableProp>,
            prefixProps: List<ImmutableProp>
        ): Boolean {
            val size = prefixProps.size
            if (props.size < size) {
                return false
            }
            for (i in 0 until size) {
                if (prefixProps[i] !== props[i]) {
                    return false
                }
            }
            return true
        }

        @JvmStatic
        fun joinedTypeBranchUpdateRootAlias(
            builder: AbstractSqlBuilder<*>,
            tableImplementor: TableImplementor<*>,
            columnProp: ImmutableProp
        ): String? {
            val astContext = builder.astContext
            if (astContext == null ||
                columnProp.isId ||
                columnProp.toOriginal().isId ||
                tableImplementor.isTreated
            ) {
                return null
            }
            val rootAlias = astContext.getJoinedTypeBranchUpdateRootAlias(tableImplementor)
            if (rootAlias == null || !tableImplementor.isRootTableProp(columnProp)) {
                return null
            }
            return rootAlias
        }

        @JvmStatic
        fun renderJoinedTypeBranchColumn(
            builder: AbstractSqlBuilder<*>,
            tableImplementor: TableImplementor<*>,
            columnProp: ImmutableProp,
            columnName: String
        ): Boolean {
            val updateAlias = joinedTypeBranchUpdateAlias(builder, tableImplementor, columnProp)
            if (updateAlias != null) {
                builder.sql(updateAlias).sql(".").sql(columnName)
                return true
            }
            val rootAlias = joinedTypeBranchUpdateRootAlias(builder, tableImplementor, columnProp)
            if (rootAlias != null) {
                builder.sql(rootAlias).sql(".").sql(columnName)
                return true
            }
            val branchAlias = joinedTypeBranchAlias(builder, tableImplementor, columnProp)
            if (branchAlias != null) {
                builder.sql(branchAlias).sql(".").sql(columnName)
                return true
            }
            return false
        }

        private fun joinedTypeBranchUpdateAlias(
            builder: AbstractSqlBuilder<*>,
            tableImplementor: TableImplementor<*>,
            columnProp: ImmutableProp
        ): String? {
            val astContext = builder.astContext
            if (astContext == null ||
                columnProp.isId ||
                columnProp.toOriginal().isId ||
                tableImplementor.isTreated
            ) {
                return null
            }
            val alias = astContext.getJoinedTypeBranchUpdateAlias(tableImplementor, columnProp)
            if (alias != null) {
                return alias
            }
            if (astContext.isJoinedTypeBranchUpdateTargetStage(tableImplementor, columnProp)) {
                return builder.assertSimple().alias(tableImplementor.realTableForRender(builder))
            }
            return null
        }

        @JvmStatic
        fun joinedTypeBranchAlias(
            builder: AbstractSqlBuilder<*>,
            tableImplementor: TableImplementor<*>,
            columnProp: ImmutableProp
        ): String? {
            val astContext = builder.astContext
            if (astContext == null ||
                columnProp.isId ||
                columnProp.toOriginal().isId ||
                tableImplementor.isTreated ||
                astContext.isJoinedTypeBranchUpdateTarget(tableImplementor)
            ) {
                return null
            }
            val stageType = tableImplementor.joinedTypeAdditionalTableType(columnProp)
            if (stageType == null ||
                !TableImplementor.isJoinedTypeBranchTableRendered(
                    builder,
                    tableImplementor,
                    stageType
                )
            ) {
                return null
            }
            return TableImplementor.joinedTypeStageAlias(
                builder.assertSimple(),
                tableImplementor,
                stageType
            )
        }

        private fun isLoaded(value: Any?, props: List<ImmutableProp>): Boolean {
            var current = value
            for (prop in props) {
                if (current == null) {
                    return true
                }
                val spi = current as ImmutableSpi
                if (!spi.__isLoaded(prop.id)) {
                    return false
                }
                current = spi.__get(prop.id)
            }
            return true
        }
    }
}
