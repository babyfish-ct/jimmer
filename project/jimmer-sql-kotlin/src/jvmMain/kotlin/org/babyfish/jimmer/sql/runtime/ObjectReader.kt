package org.babyfish.jimmer.sql.runtime

import org.babyfish.jimmer.DraftConsumerUncheckedException
import org.babyfish.jimmer.meta.ImmutableProp
import org.babyfish.jimmer.meta.ImmutableType
import org.babyfish.jimmer.meta.InheritanceInfo
import org.babyfish.jimmer.meta.PropId
import org.babyfish.jimmer.runtime.DraftSpi
import org.babyfish.jimmer.sql.exception.ExecutionException
import java.sql.ResultSet
import java.sql.SQLException

class ObjectReader(
    private val type: ImmutableType,
    private val idReader: Reader<*>,
    nonIdReadersArg: Map<ImmutableProp, Reader<*>>,
    discriminatorReaderArg: Reader<*>?,
    typeBranchReadersArg: List<TypeBranchReader>?,
    private val shownPropIds: List<PropId>?,
    private val hiddenPropsIds: List<PropId>?,
) : Reader<Any?> {

    private val nonIdPropIds: Array<PropId>

    private val nonIdReaders: Array<Reader<*>>

    private val idViewPropIds: Array<PropId>

    private val idViewBasePropIds: Array<PropId>

    private val discriminatorReader: Reader<*>?

    private val discriminatorPropId: PropId?

    private val discriminatorTypeMap: Map<Any?, ImmutableType>?

    private val typeBranchReaders: Array<TypeBranchReader>

    init {
        val actualDiscriminatorReader = discriminatorReader(type, discriminatorReaderArg)
        val idViewPropIdList = ArrayList<PropId>()
        val idViewBasePropIdList = ArrayList<PropId>()
        val nonIdPropIdList = ArrayList<PropId>()
        val nonIdReaderList = ArrayList<Reader<*>>()
        var discriminatorPropId: PropId? = null
        for ((prop, reader) in nonIdReadersArg) {
            if (actualDiscriminatorReader != null && prop.isDiscriminator) {
                discriminatorPropId = prop.id
                continue
            }
            val idViewBaseProp = prop.idViewBaseProp
            if (idViewBaseProp != null) {
                idViewPropIdList.add(prop.id)
                idViewBasePropIdList.add(idViewBaseProp.id)
            }
            nonIdPropIdList.add(prop.id)
            nonIdReaderList.add(reader)
        }

        this.nonIdPropIds = nonIdPropIdList.toTypedArray()
        this.nonIdReaders = nonIdReaderList.toTypedArray()
        this.idViewPropIds = idViewPropIdList.toTypedArray()
        this.idViewBasePropIds = idViewBasePropIdList.toTypedArray()
        this.discriminatorReader = actualDiscriminatorReader
        this.discriminatorPropId = discriminatorPropId
        this.discriminatorTypeMap = if (actualDiscriminatorReader != null) {
            type.inheritanceInfo?.discriminatorTypeMap
        } else {
            null
        }
        this.typeBranchReaders = typeBranchReadersArg?.toTypedArray() ?: emptyArray()
    }

    override fun skip(ctx: Reader.Context) {
        idReader.skip(ctx)
        if (discriminatorReader != null) {
            discriminatorReader.skip(ctx)
        }
        for (reader in nonIdReaders) {
            reader.skip(ctx)
        }
        for (typeBranchReader in typeBranchReaders) {
            typeBranchReader.skip(ctx)
        }
    }

    @Throws(SQLException::class)
    override fun read(rs: ResultSet, ctx: Reader.Context): Any? {
        val id = idReader.read(rs, ctx)
        if (id == null) {
            if (discriminatorReader != null) {
                discriminatorReader.skip(ctx)
            }
            for (reader in nonIdReaders) {
                reader.skip(ctx)
            }
            for (typeBranchReader in typeBranchReaders) {
                typeBranchReader.skip(ctx)
            }
            return null
        }
        val discriminatorValue = readDiscriminator(rs, ctx)
        val actualType = actualType(discriminatorValue)
        val spi = actualType.draftFactory.apply(ctx.draftContext(), null) as DraftSpi
        spi.__set(type.idProp.id, id)
        setDiscriminator(spi, discriminatorValue)
        val size = nonIdReaders.size
        for (i in 0 until size) {
            set(spi, nonIdPropIds[i], nonIdReaders[i].read(rs, ctx))
        }
        showOrHide(spi)
        for (typeBranchReader in typeBranchReaders) {
            typeBranchReader.read(rs, ctx, actualType, spi)
        }
        return ctx.resolve(spi)
    }

    @Throws(SQLException::class)
    private fun readDiscriminator(rs: ResultSet, ctx: Reader.Context): Any? {
        val reader = discriminatorReader
        return if (reader != null) reader.read(rs, ctx) else null
    }

    private fun actualType(discriminatorValue: Any?): ImmutableType {
        if (discriminatorReader == null) {
            return type
        }
        val map = discriminatorTypeMap ?: return type
        val actualType = map[discriminatorValue]
            ?: throw ExecutionException(
                "Cannot resolve the concrete type of \"" +
                    type +
                    "\" because there is no type mapped by discriminator value \"" +
                    discriminatorValue +
                    "\""
            )
        return actualType
    }

    private fun setDiscriminator(spi: DraftSpi, discriminatorValue: Any?) {
        val propId = discriminatorPropId
        if (propId != null) {
            set(spi, propId, discriminatorValue)
        }
    }

    private fun showOrHide(spi: DraftSpi) {
        try {
            for (i in idViewBasePropIds.size - 1 downTo 0) {
                spi.__show(idViewPropIds[i], true)
                spi.__show(idViewBasePropIds[i], false)
            }
            if (shownPropIds != null) {
                for (propId in shownPropIds) {
                    spi.__show(propId, true)
                }
            }
            if (hiddenPropsIds != null) {
                for (propId in hiddenPropsIds) {
                    spi.__show(propId, false)
                }
            }
        } catch (ex: Throwable) {
            throw DraftConsumerUncheckedException.rethrow(ex)
        }
    }

    class TypeBranchReader(
        private val type: ImmutableType,
        nonIdReadersArg: Map<ImmutableProp, Reader<*>>,
        private val shownPropIds: List<PropId>?,
        private val hiddenPropsIds: List<PropId>?,
    ) {

        private val nonIdPropIds: Array<PropId>

        private val nonIdReaders: Array<Reader<*>>

        private val idViewPropIds: Array<PropId>

        private val idViewBasePropIds: Array<PropId>

        init {
            val idViewPropIdList = ArrayList<PropId>()
            val idViewBasePropIdList = ArrayList<PropId>()
            val nonIdPropIdList = ArrayList<PropId>()
            val nonIdReaderList = ArrayList<Reader<*>>()
            for ((prop, reader) in nonIdReadersArg) {
                if (prop.isDiscriminator) {
                    continue
                }
                val idViewBaseProp = prop.idViewBaseProp
                if (idViewBaseProp != null) {
                    idViewPropIdList.add(prop.id)
                    idViewBasePropIdList.add(idViewBaseProp.id)
                }
                nonIdPropIdList.add(prop.id)
                nonIdReaderList.add(reader)
            }
            this.nonIdPropIds = nonIdPropIdList.toTypedArray()
            this.nonIdReaders = nonIdReaderList.toTypedArray()
            this.idViewPropIds = idViewPropIdList.toTypedArray()
            this.idViewBasePropIds = idViewBasePropIdList.toTypedArray()
        }

        fun skip(ctx: Reader.Context) {
            for (reader in nonIdReaders) {
                reader.skip(ctx)
            }
        }

        @Throws(SQLException::class)
        fun read(rs: ResultSet, ctx: Reader.Context, actualType: ImmutableType, spi: DraftSpi) {
            if (!type.isAssignableFrom(actualType)) {
                skip(ctx)
                return
            }
            for (i in nonIdReaders.indices) {
                set(spi, nonIdPropIds[i], nonIdReaders[i].read(rs, ctx))
            }
            showOrHide(spi)
        }

        private fun showOrHide(spi: DraftSpi) {
            try {
                for (i in idViewBasePropIds.size - 1 downTo 0) {
                    spi.__show(idViewPropIds[i], true)
                    spi.__show(idViewBasePropIds[i], false)
                }
                if (shownPropIds != null) {
                    for (propId in shownPropIds) {
                        spi.__show(propId, true)
                    }
                }
                if (hiddenPropsIds != null) {
                    for (propId in hiddenPropsIds) {
                        spi.__show(propId, false)
                    }
                }
            } catch (ex: Throwable) {
                throw DraftConsumerUncheckedException.rethrow(ex)
            }
        }
    }

    companion object {

        @JvmStatic
        fun discriminatorReader(sqlClient: JSqlClientImplementor, type: ImmutableType): Reader<*>? {
            val inheritanceInfo = type.inheritanceInfo ?: return null
            if (!requiresDiscriminator(inheritanceInfo, type)) {
                return null
            }
            return sqlClient.getReader(inheritanceInfo.discriminatorProp)
        }

        private fun discriminatorReader(type: ImmutableType, reader: Reader<*>?): Reader<*>? {
            if (reader == null) {
                return null
            }
            val inheritanceInfo = type.inheritanceInfo ?: return null
            if (!requiresDiscriminator(inheritanceInfo, type)) {
                return null
            }
            return reader
        }

        private fun requiresDiscriminator(inheritanceInfo: InheritanceInfo, type: ImmutableType): Boolean {
            val concreteTypes = inheritanceInfo.getConcreteTypes(type)
            return concreteTypes.size != 1 || concreteTypes.iterator().next() !== type
        }

        private fun set(spi: DraftSpi, propId: PropId, value: Any?) {
            try {
                spi.__set(propId, value)
            } catch (ex: Throwable) {
                throw DraftConsumerUncheckedException.rethrow(ex)
            }
        }
    }
}
