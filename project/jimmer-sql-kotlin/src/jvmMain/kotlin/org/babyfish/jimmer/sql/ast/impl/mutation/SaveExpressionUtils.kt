package org.babyfish.jimmer.sql.ast.impl.mutation

import org.babyfish.jimmer.meta.ImmutableProp
import org.babyfish.jimmer.meta.ImmutableType
import org.babyfish.jimmer.meta.InheritanceInfo
import org.babyfish.jimmer.sql.InheritanceType
import org.babyfish.jimmer.sql.ast.impl.Ast
import org.babyfish.jimmer.sql.ast.impl.AstContext
import org.babyfish.jimmer.sql.ast.impl.AstVisitor
import org.babyfish.jimmer.sql.ast.impl.query.FilterLevel
import org.babyfish.jimmer.sql.ast.impl.query.MutableRootQueryImpl
import org.babyfish.jimmer.sql.ast.impl.table.RealTable
import org.babyfish.jimmer.sql.ast.impl.table.TableImplementor
import org.babyfish.jimmer.sql.ast.impl.table.TableUtils
import org.babyfish.jimmer.sql.ast.impl.value.PropertyGetter
import org.babyfish.jimmer.sql.ast.table.Table
import org.babyfish.jimmer.sql.ast.table.spi.TableProxy
import org.babyfish.jimmer.sql.ast.table.spi.UntypedJoinDisabledTableProxy
import org.babyfish.jimmer.sql.runtime.ExecutionPurpose
import org.babyfish.jimmer.sql.runtime.JSqlClientImplementor

object SaveExpressionUtils {

    @JvmStatic
    fun table(
        sqlClient: JSqlClientImplementor,
        type: ImmutableType,
        disabledJoinReason: String
    ): Table<*> {
        val query = MutableRootQueryImpl<Table<*>>(
            sqlClient,
            type,
            ExecutionPurpose.MUTATE,
            FilterLevel.DEFAULT
        )
        val table: Table<*> = query.getTable<Table<*>>()
        return TableUtils.disableJoin(table, disabledJoinReason)
    }

    @JvmStatic
    fun physicalTableType(type: ImmutableType): ImmutableType {
        val info: InheritanceInfo? = type.inheritanceInfo
        return if (info != null && info.strategy == InheritanceType.SINGLE_TABLE) {
            info.rootType
        } else {
            type
        }
    }

    @JvmStatic
    fun belongsToTable(prop: ImmutableProp, tableType: ImmutableType): Boolean {
        val declaringType = prop.declaringType
        return declaringType === tableType || physicalTableType(declaringType) === tableType
    }

    @JvmStatic
    fun singleColumnGetter(
        sqlClient: JSqlClientImplementor,
        prop: ImmutableProp
    ): PropertyGetter? {
        val getters = PropertyGetter.propertyGetters(sqlClient, prop)
        return if (getters.size == 1 && getters[0].metadata().columnName != null) {
            getters[0]
        } else {
            null
        }
    }

    @JvmStatic
    fun validate(
        ast: Ast,
        sqlClient: JSqlClientImplementor,
        tableType: ImmutableType,
        shape: Shape,
        expressionDescription: String,
        referenceDescription: String
    ): List<PropertyGetter> {
        val inputGetters = ArrayList<PropertyGetter>()
        ast.accept(object : AstVisitor(AstContext(sqlClient)) {

            override fun visitTableReference(
                table: RealTable,
                prop: ImmutableProp?,
                rawId: Boolean
            ) {
                if (prop == null || !belongsToTable(prop, tableType) || !prop.isColumnDefinition) {
                    throw IllegalArgumentException(
                        "$expressionDescription can only read local physical target properties"
                    )
                }
            }

            override fun visitSaveInputValue(prop: ImmutableProp) {
                val getter = singleColumnGetter(sqlClient, prop)
                if (getter == null || !belongsToTable(prop, tableType)) {
                    throw IllegalArgumentException(
                        "$expressionDescription can only read local physical scalar input properties"
                    )
                }
                if (!shape.contains(getter)) {
                    throw IllegalArgumentException(
                        "The input property \"$prop\" referenced by $referenceDescription is unloaded"
                    )
                }
                if (!inputGetters.contains(getter)) {
                    inputGetters.add(getter)
                }
            }
        })
        return inputGetters
    }
}
