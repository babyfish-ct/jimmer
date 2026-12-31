package org.babyfish.jimmer.sql.ast.impl.mutation

import org.babyfish.jimmer.sql.ast.impl.render.AbstractSqlBuilder

import org.babyfish.jimmer.meta.ImmutableProp
import org.babyfish.jimmer.meta.ImmutableType
import org.babyfish.jimmer.meta.InheritanceInfo
import org.babyfish.jimmer.sql.ast.TypeMatchMode
import org.babyfish.jimmer.sql.ast.impl.Variables
import org.babyfish.jimmer.sql.ast.impl.render.BatchSqlBuilder
import org.babyfish.jimmer.sql.ast.impl.value.PropertyGetter
import org.babyfish.jimmer.sql.exception.ExecutionException
import org.babyfish.jimmer.sql.meta.MetadataStrategy
import org.babyfish.jimmer.sql.meta.SingleColumn
import org.babyfish.jimmer.sql.runtime.JSqlClientImplementor
import org.babyfish.jimmer.sql.runtime.SqlBuilder
import java.util.Collections

object InheritanceMutationUtils {

    private const val ROOT_GUARD_ALIAS = "tb_root_"

    @JvmStatic
    fun deletedTypes(
        inheritanceInfo: InheritanceInfo?,
        type: ImmutableType,
        typeMatchMode: TypeMatchMode
    ): Collection<ImmutableType> {
        if (inheritanceInfo == null) {
            return Collections.singleton(type)
        }
        val resolvedMode = TypeMatchModes.resolve(type, typeMatchMode)
        if (resolvedMode == TypeMatchMode.EXACT) {
            if (!type.isInstantiable) {
                throw ExecutionException(
                    "Cannot delete inheritance entity type \"" +
                        type +
                        "\" exactly because it is abstract. Delete an instantiable type or use " +
                        TypeMatchMode.POLYMORPHIC +
                        " type match mode."
                )
            }
            return Collections.singleton(type)
        }
        val types = inheritanceInfo.getConcreteTypes(type)
        if (types.isEmpty()) {
            throw ExecutionException(
                "Cannot delete inheritance entity type \"" +
                    type +
                    "\" polymorphically because it has no instantiable type"
            )
        }
        return types
    }

    @JvmStatic
    fun joinedTableTypes(rootType: ImmutableType, type: ImmutableType): List<ImmutableType> {
        val tableTypes = ArrayList<ImmutableType>()
        var t: ImmutableType = type
        while (t !== rootType) {
            if (t.isEntity) {
                tableTypes.add(t)
            }
            t = t.primarySuperType!!
        }
        return tableTypes
    }

    @JvmStatic
    fun joinedCleanupTableTypeComparator(strategy: MetadataStrategy): Comparator<ImmutableType> =
        Comparator { a, b ->
            var cmp = Integer.compare(b.allTypes.size, a.allTypes.size)
            if (cmp != 0) {
                return@Comparator cmp
            }
            cmp = a.getTableName(strategy).compareTo(b.getTableName(strategy))
            if (cmp != 0) {
                return@Comparator cmp
            }
            a.javaClass.name.compareTo(b.javaClass.name)
        }

    @JvmStatic
    fun discriminatorValues(
        inheritanceInfo: InheritanceInfo,
        types: Collection<ImmutableType>
    ): List<Any?> {
        val values = ArrayList<Any?>()
        for (type in types) {
            val value = inheritanceInfo.getDiscriminatorValue(type)
            if (value != null) {
                values.add(value)
            }
        }
        return values
    }

    @JvmStatic
    fun renderDiscriminatorPredicate(
        builder: SqlBuilder,
        tableType: ImmutableType,
        deletedTypes: Collection<ImmutableType>
    ) {
        val inheritanceInfo = tableType.inheritanceInfo
        if (inheritanceInfo == null || inheritanceInfo.rootType !== tableType) {
            return
        }
        val values = discriminatorValues(inheritanceInfo, deletedTypes)
        if (values.isEmpty()) {
            return
        }
        val discriminatorProp = inheritanceInfo.discriminatorProp
        val sqlClient = builder.astContext.sqlClient
        builder.sql(" and ")
            .sql(discriminatorProp.getStorage<SingleColumn>(sqlClient.metadataStrategy)!!.name)
        if (values.size == 1) {
            builder.sql(" = ")
                .variable(Variables.process(values[0], discriminatorProp, sqlClient))
        } else {
            builder.sql(" in ")
            builder.enter(AbstractSqlBuilder.ScopeType.LIST)
            for (value in values) {
                builder.separator()
                    .variable(Variables.process(value, discriminatorProp, sqlClient))
            }
            builder.leave()
        }
    }

    @JvmStatic
    fun renderJoinedChildRootGuard(
        builder: SqlBuilder,
        rootType: ImmutableType,
        inheritanceInfo: InheritanceInfo,
        sourcePrefix: String,
        idGetter: PropertyGetter,
        discriminatorGetter: PropertyGetter
    ) {
        val strategy = builder.astContext.sqlClient.metadataStrategy
        renderJoinedChildRootGuardPrefix(builder, rootType, strategy)
        builder
            .sql(sourcePrefix)
            .sql(idGetter)
            .sql(" and ")
            .sql(ROOT_GUARD_ALIAS)
            .sql(".")
            .sql(discriminatorColumnName(inheritanceInfo, strategy))
            .sql(" = ")
            .sql(sourcePrefix)
            .sql(discriminatorGetter)
            .sql(")")
    }

    @JvmStatic
    fun renderJoinedChildRootGuard(
        builder: BatchSqlBuilder,
        sqlClient: JSqlClientImplementor,
        rootType: ImmutableType,
        inheritanceInfo: InheritanceInfo,
        idGetters: List<PropertyGetter>,
        discriminatorGetter: PropertyGetter
    ) {
        val strategy = sqlClient.metadataStrategy
        renderJoinedChildRootGuardPrefix(builder, rootType, strategy)
        for (idGetter in idGetters) {
            builder.variable(idGetter)
        }
        builder
            .sql(" and ")
            .sql(ROOT_GUARD_ALIAS)
            .sql(".")
            .sql(discriminatorColumnName(inheritanceInfo, strategy))
            .sql(" = ")
            .variable(discriminatorGetter)
            .sql(")")
    }

    private fun renderJoinedChildRootGuardPrefix(
        builder: SqlBuilder,
        rootType: ImmutableType,
        strategy: MetadataStrategy
    ) {
        builder
            .sql("exists(select 1 from ")
            .sql(rootType.getTableName(strategy))
            .sql(" ")
            .sql(ROOT_GUARD_ALIAS)
            .sql(" where ")
            .sql(ROOT_GUARD_ALIAS)
            .sql(".")
            .sql(rootIdColumnName(rootType, strategy))
            .sql(" = ")
    }

    private fun renderJoinedChildRootGuardPrefix(
        builder: BatchSqlBuilder,
        rootType: ImmutableType,
        strategy: MetadataStrategy
    ) {
        builder
            .sql("exists(select 1 from ")
            .sql(rootType.getTableName(strategy))
            .sql(" ")
            .sql(ROOT_GUARD_ALIAS)
            .sql(" where ")
            .sql(ROOT_GUARD_ALIAS)
            .sql(".")
            .sql(rootIdColumnName(rootType, strategy))
            .sql(" = ")
    }

    private fun rootIdColumnName(rootType: ImmutableType, strategy: MetadataStrategy): String =
        rootType.idProp.getStorage<SingleColumn>(strategy)!!.name

    private fun discriminatorColumnName(
        inheritanceInfo: InheritanceInfo,
        strategy: MetadataStrategy
    ): String =
        inheritanceInfo.discriminatorProp.getStorage<SingleColumn>(strategy)!!.name
}
