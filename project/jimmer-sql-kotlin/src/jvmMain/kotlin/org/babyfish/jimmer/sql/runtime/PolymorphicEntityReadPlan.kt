package org.babyfish.jimmer.sql.runtime

import org.babyfish.jimmer.DraftConsumerUncheckedException
import org.babyfish.jimmer.meta.ImmutableProp
import org.babyfish.jimmer.meta.ImmutableType
import org.babyfish.jimmer.meta.InheritanceInfo
import org.babyfish.jimmer.runtime.DraftSpi
import org.babyfish.jimmer.runtime.ImmutableSpi
import org.babyfish.jimmer.sql.InheritanceType
import org.babyfish.jimmer.sql.ast.impl.AstContext
import org.babyfish.jimmer.sql.ast.impl.render.AbstractSqlBuilder
import org.babyfish.jimmer.sql.ast.impl.value.ValueGetter
import org.babyfish.jimmer.sql.ast.mutation.QueryReason
import org.babyfish.jimmer.sql.ast.tuple.Tuple3
import org.babyfish.jimmer.sql.exception.ExecutionException
import org.babyfish.jimmer.sql.meta.ColumnDefinition
import org.babyfish.jimmer.sql.meta.FormulaTemplate
import org.babyfish.jimmer.sql.meta.MetadataStrategy
import org.babyfish.jimmer.sql.meta.SqlTemplate
import java.sql.Connection
import java.sql.ResultSet
import java.sql.SQLException
import java.util.ArrayList
import java.util.Collections
import java.util.LinkedHashMap
import java.util.LinkedHashSet

class PolymorphicEntityReadPlan private constructor(
    private val sqlClient: JSqlClientImplementor,
    private val rootType: ImmutableType,
) {

    private val inheritanceInfo: InheritanceInfo

    private val idProp: ImmutableProp

    private val discriminatorProp: ImmutableProp

    private val idSlot: Slot

    private val rootSlots: List<Slot>

    private val segments: List<Segment>

    private val discriminatorTypeMap: Map<Any?, ImmutableType>

    private val discriminatorValueGetter: ValueGetter

    init {
        val inheritanceInfo = rootType.inheritanceInfo
        if (inheritanceInfo == null || inheritanceInfo.rootType !== rootType) {
            throw IllegalArgumentException(
                "The type \"" +
                    rootType +
                    "\" is not an inheritance root type"
            )
        }
        this.inheritanceInfo = inheritanceInfo
        this.idProp = rootType.idProp
        this.discriminatorProp = inheritanceInfo.discriminatorProp
        this.discriminatorTypeMap = inheritanceInfo.discriminatorTypeMap
        this.discriminatorValueGetter = ValueGetter.valueGetters(sqlClient, discriminatorProp)[0]
        this.idSlot = Slot(sqlClient, idProp, ROOT_ALIAS)
        this.rootSlots = createRootSlots()
        this.segments = createSegments()
    }

    @Throws(SQLException::class)
    private fun readByIds(
        con: Connection?,
        reason: QueryReason,
        ids: Collection<*>,
        exceptionTranslator: ExceptionTranslator<Exception>?,
    ): List<ImmutableSpi> {
        val sql = buildSql(ids)
        return sqlClient.executor.execute(
            Executor.Args<List<ImmutableSpi>>(
                sqlClient,
                con,
                sql._1,
                sql._2,
                sql._3,
                ExecutionPurpose.command(reason),
                exceptionTranslator,
                null
            ) { stmt, _ ->
                val rows = ArrayList<ImmutableSpi>()
                val readerContext = Reader.Context(null, sqlClient)
                stmt.executeQuery().use { rs ->
                    while (rs.next()) {
                        readerContext.resetCol()
                        val row = read(rs, readerContext)
                        if (row != null) {
                            rows.add(row)
                        }
                    }
                }
                rows
            }
        )
    }

    private fun buildSql(ids: Collection<*>): Tuple3<String, List<Any?>, List<Int>?> {
        val strategy = sqlClient.metadataStrategy
        val builder = SqlBuilder(AstContext(sqlClient))
        builder.sql("select ")
        builder.enter(AbstractSqlBuilder.ScopeType.COMMA)
        renderSlot(builder, idSlot)
        for (slot in rootSlots) {
            builder.separator()
            renderSlot(builder, slot)
        }
        for (segment in segments) {
            for (slot in segment.slots) {
                builder.separator()
                renderSlot(builder, slot)
            }
        }
        builder.leave()
        builder
            .sql(" from ")
            .sql(rootType.getTableName(strategy))
            .sql(" ")
            .sql(ROOT_ALIAS)
        if (inheritanceInfo.strategy == InheritanceType.JOINED) {
            for (segment in segments) {
                renderJoinedTable(builder, segment)
            }
        }
        builder.sql(" where ")
        renderIdIn(builder, ids)
        builder.sql(" order by ")
        builder.definition(ROOT_ALIAS, idProp.getStorage<ColumnDefinition>(strategy)!!)
        return builder.build()
    }

    private fun renderSlot(builder: SqlBuilder, slot: Slot) {
        val template: SqlTemplate? = slot.prop.sqlTemplate
        if (template is FormulaTemplate) {
            builder.sql(template.toSql(slot.alias))
        } else {
            builder.definition(
                slot.alias,
                slot.prop.getStorage<ColumnDefinition>(sqlClient.metadataStrategy)!!
            )
        }
    }

    private fun renderJoinedTable(builder: SqlBuilder, segment: Segment) {
        val strategy = sqlClient.metadataStrategy
        builder
            .sql(" left join ")
            .sql(segment.tableType.getTableName(strategy))
            .sql(" ")
            .sql(segment.alias)
            .sql(" on ")
        renderIdEquality(builder, segment)
        builder.sql(" and ")
        renderDiscriminatorCondition(builder, segment)
    }

    private fun renderIdEquality(builder: SqlBuilder, segment: Segment) {
        val rootIdDefinition = idProp.getStorage<ColumnDefinition>(sqlClient.metadataStrategy)!!
        val childIdDefinition =
            segment.tableType.idProp.getStorage<ColumnDefinition>(sqlClient.metadataStrategy)!!
        builder.enter(AbstractSqlBuilder.ScopeType.AND)
        val size = rootIdDefinition.size()
        for (i in 0 until size) {
            builder.separator()
            builder
                .sql(segment.alias)
                .sql(".")
                .sql(childIdDefinition.name(i))
                .sql(" = ")
                .sql(ROOT_ALIAS)
                .sql(".")
                .sql(rootIdDefinition.name(i))
        }
        builder.leave()
    }

    private fun renderDiscriminatorCondition(builder: SqlBuilder, segment: Segment) {
        val definition = discriminatorProp.getStorage<ColumnDefinition>(sqlClient.metadataStrategy)!!
        builder.definition(ROOT_ALIAS, definition)
        if (segment.discriminatorValues.size == 1) {
            builder.sql(" = ")
            builder.variable(segment.discriminatorValues[0])
        } else {
            builder.sql(" in ")
            builder.enter(AbstractSqlBuilder.ScopeType.LIST)
            for (value in segment.discriminatorValues) {
                builder.separator()
                builder.variable(value)
            }
            builder.leave()
        }
    }

    private fun renderIdIn(builder: SqlBuilder, ids: Collection<*>) {
        val idGetters = ValueGetter.valueGetters(sqlClient, idProp)
        if (idGetters.size == 1) {
            renderAliasedGetter(builder, idGetters[0])
            if (ids.size == 1) {
                builder.sql(" = ")
                builder.variable(idGetters[0].get(ids.iterator().next()))
            } else {
                builder.sql(" in ")
                builder.enter(AbstractSqlBuilder.ScopeType.LIST)
                for (id in ids) {
                    builder.separator()
                    builder.variable(idGetters[0].get(id))
                }
                builder.leave()
            }
            return
        }
        if (sqlClient.dialect.isTupleSupported()) {
            builder.enter(AbstractSqlBuilder.ScopeType.TUPLE)
            for (getter in idGetters) {
                builder.separator()
                renderAliasedGetter(builder, getter)
            }
            builder.leave()
            builder.sql(" in ")
            builder.enter(AbstractSqlBuilder.ScopeType.LIST)
            for (id in ids) {
                builder.separator()
                builder.enter(AbstractSqlBuilder.ScopeType.TUPLE)
                for (getter in idGetters) {
                    builder.separator()
                    builder.variable(getter.get(id))
                }
                builder.leave()
            }
            builder.leave()
            return
        }
        builder.enter(AbstractSqlBuilder.ScopeType.OR)
        for (id in ids) {
            builder.separator()
            builder.enter(AbstractSqlBuilder.ScopeType.AND)
            for (getter in idGetters) {
                builder.separator()
                renderAliasedGetter(builder, getter)
                builder.sql(" = ")
                builder.variable(getter.get(id))
            }
            builder.leave()
        }
        builder.leave()
    }

    private fun renderAliasedGetter(builder: SqlBuilder, getter: ValueGetter) {
        builder
            .sql(ROOT_ALIAS)
            .sql(".")
            .sql(getter.metadata().columnName ?: "null")
    }

    @Throws(SQLException::class)
    private fun read(rs: ResultSet, ctx: Reader.Context): ImmutableSpi? {
        val id = idSlot.reader!!.read(rs, ctx)
        if (id == null) {
            skip(ctx)
            return null
        }
        val values = LinkedHashMap<ImmutableProp, Any?>()
        var discriminator: Any? = null
        for (slot in rootSlots) {
            val value = slot.reader!!.read(rs, ctx)
            values[slot.prop] = value
            if (slot.prop.toOriginal() === discriminatorProp.toOriginal()) {
                discriminator = value
            }
        }
        val actualType = discriminatorTypeMap[discriminator]
            ?: throw ExecutionException(
                "Cannot resolve the concrete type of \"" +
                    rootType +
                    "\" because there is no type mapped by discriminator value \"" +
                    discriminator +
                    "\""
            )
        for (segment in segments) {
            val used = segment.tableType.isAssignableFrom(actualType)
            for (slot in segment.slots) {
                val value = slot.reader!!.read(rs, ctx)
                if (used) {
                    values[slot.prop] = value
                }
            }
        }
        val spi = actualType.draftFactory.apply(ctx.draftContext(), null) as DraftSpi
        spi.__set(actualType.idProp.id, id)
        try {
            for ((prop, value) in values) {
                spi.__set(prop.id, value)
            }
        } catch (ex: Throwable) {
            throw DraftConsumerUncheckedException.rethrow(ex)
        }
        return ctx.resolve(spi) as ImmutableSpi
    }

    private fun skip(ctx: Reader.Context) {
        for (slot in rootSlots) {
            slot.reader!!.skip(ctx)
        }
        for (segment in segments) {
            for (slot in segment.slots) {
                slot.reader!!.skip(ctx)
            }
        }
    }

    private fun createRootSlots(): List<Slot> {
        val slotMap = LinkedHashMap<ImmutableProp, Slot>()
        var hasDiscriminator = false
        for (prop in rootType.selectableProps.values) {
            if (prop.isId) {
                continue
            }
            val readableProp = readableProp(prop)
            val slot = slot(readableProp, ROOT_ALIAS)
            if (slot != null) {
                slotMap[readableProp] = slot
                if (readableProp.toOriginal() === discriminatorProp.toOriginal()) {
                    hasDiscriminator = true
                }
            }
        }
        if (!hasDiscriminator) {
            val slot = slot(discriminatorProp, ROOT_ALIAS)
            if (slot != null) {
                slotMap[discriminatorProp] = slot
            }
        }
        return Collections.unmodifiableList(ArrayList(slotMap.values))
    }

    private fun createSegments(): List<Segment> {
        val tableTypes = nonRootTableTypes()
        if (tableTypes.isEmpty()) {
            return Collections.emptyList()
        }
        val segments = ArrayList<Segment>(tableTypes.size)
        var index = 1
        for (tableType in tableTypes) {
            val parentType = parentTableType(tableType)
            val alias = if (inheritanceInfo.strategy == InheritanceType.SINGLE_TABLE) {
                ROOT_ALIAS
            } else {
                "tb_1__sub_" + index + "_"
            }
            val slots = slots(tableType, parentType, alias)
            if (slots.isNotEmpty()) {
                segments.add(
                    Segment(
                        tableType,
                        alias,
                        slots,
                        discriminatorValues(tableType)
                    )
                )
                if (inheritanceInfo.strategy == InheritanceType.JOINED) {
                    index++
                }
            }
        }
        return Collections.unmodifiableList(segments)
    }

    private fun nonRootTableTypes(): List<ImmutableType> {
        val tableTypes = LinkedHashSet<ImmutableType>()
        for (concreteType in concreteTypes()) {
            for (type in pathFromRoot(concreteType)) {
                if (type !== rootType) {
                    tableTypes.add(type)
                }
            }
        }
        val list = ArrayList(tableTypes)
        list.sortWith(
            compareBy<ImmutableType>(
                { pathFromRoot(it).size },
                { it.javaClass.name }
            )
        )
        return list
    }

    private fun slots(tableType: ImmutableType, parentType: ImmutableType, alias: String): List<Slot> {
        val slotMap = LinkedHashMap<ImmutableProp, Slot>()
        for (prop in tableType.selectableProps.values) {
            if (prop.isId) {
                continue
            }
            val readableProp = readableProp(prop)
            val declaringType = readableProp.toOriginal().declaringType
            if (declaringType.isAssignableFrom(tableType) &&
                !declaringType.isAssignableFrom(parentType)
            ) {
                val slot = slot(readableProp, alias)
                if (slot != null) {
                    slotMap[readableProp] = slot
                }
            }
        }
        return Collections.unmodifiableList(ArrayList(slotMap.values))
    }

    private fun slot(prop: ImmutableProp, alias: String): Slot? {
        val reader = sqlClient.getReader(prop)
        if (reader == null) {
            return null
        }
        if (!prop.isColumnDefinition && prop.sqlTemplate !is FormulaTemplate) {
            return null
        }
        return Slot(sqlClient, prop, alias)
    }

    private fun parentTableType(tableType: ImmutableType): ImmutableType {
        var parent: ImmutableType? = tableType.primarySuperType
        while (parent != null && parent.isMappedSuperclass) {
            parent = parent.primarySuperType
        }
        return parent ?: rootType
    }

    private fun concreteTypes(): List<ImmutableType> {
        val types = ArrayList(discriminatorTypeMap.values)
        types.sortWith(compareBy { it.javaClass.name })
        return types
    }

    private fun pathFromRoot(type: ImmutableType): List<ImmutableType> {
        val path = ArrayList<ImmutableType>()
        var t: ImmutableType? = type
        while (t != null && t !== rootType) {
            if (t.isEntity) {
                path.add(t)
            }
            t = t.primarySuperType
        }
        Collections.reverse(path)
        return path
    }

    private fun discriminatorValues(tableType: ImmutableType): List<Any?> {
        val values = ArrayList<Any?>()
        for (concreteType in concreteTypes()) {
            if (!tableType.isAssignableFrom(concreteType)) {
                continue
            }
            val discriminatorValue = inheritanceInfo.getDiscriminatorValue(concreteType)
            if (discriminatorValue != null) {
                values.add(discriminatorValueGetter.get(discriminatorValue))
            }
        }
        return Collections.unmodifiableList(values)
    }

    private class Slot(
        sqlClient: JSqlClientImplementor,
        val prop: ImmutableProp,
        val alias: String,
    ) {
        val reader: Reader<*>? = sqlClient.getReader(prop)
    }

    private class Segment(
        val tableType: ImmutableType,
        val alias: String,
        val slots: List<Slot>,
        val discriminatorValues: List<Any?>,
    )

    companion object {

        private const val ROOT_ALIAS = "tb_1_"

        private fun readableProp(prop: ImmutableProp): ImmutableProp =
            prop.idViewProp ?: prop

        @JvmStatic
        @Throws(SQLException::class)
        fun readByIds(
            sqlClient: JSqlClientImplementor,
            con: Connection?,
            rootType: ImmutableType,
            reason: QueryReason,
            ids: Collection<*>,
            exceptionTranslator: ExceptionTranslator<Exception>?,
        ): List<ImmutableSpi> {
            if (ids.isEmpty()) {
                return Collections.emptyList()
            }
            return PolymorphicEntityReadPlan(sqlClient, rootType).readByIds(
                con,
                reason,
                ids,
                exceptionTranslator
            )
        }
    }
}
