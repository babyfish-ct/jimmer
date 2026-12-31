package org.babyfish.jimmer.sql.runtime

import org.babyfish.jimmer.meta.EmbeddedLevel
import org.babyfish.jimmer.meta.ImmutableProp
import org.babyfish.jimmer.meta.ImmutableType
import org.babyfish.jimmer.meta.PropId
import org.babyfish.jimmer.meta.TargetLevel
import org.babyfish.jimmer.sql.ast.PropExpression
import org.babyfish.jimmer.sql.ast.Selection
import org.babyfish.jimmer.sql.ast.embedded.AbstractTypedEmbeddedPropExpression
import org.babyfish.jimmer.sql.ast.impl.ExpressionImplementor
import org.babyfish.jimmer.sql.ast.impl.table.TableSelection
import org.babyfish.jimmer.sql.ast.table.Table
import org.babyfish.jimmer.sql.ast.table.spi.PropExpressionImplementor
import org.babyfish.jimmer.sql.fetcher.Field
import org.babyfish.jimmer.sql.fetcher.Fetcher
import org.babyfish.jimmer.sql.fetcher.impl.FetcherSelection
import org.babyfish.jimmer.sql.fetcher.impl.FetcherUtil
import org.babyfish.jimmer.sql.fetcher.impl.JoinFetchFieldVisitor
import java.util.Collections

object Readers {

    @JvmStatic
    fun createReader(
        sqlClient: JSqlClientImplementor,
        selections: List<Selection<*>>,
        tupleCreator: TupleCreator<*>?,
    ): Reader<*> {
        val size = selections.size
        if (tupleCreator != null) {
            val readers = Array<Reader<*>>(size) { createSingleReader(sqlClient, selections[it]) }
            if (FetcherUtil.hasFetchColumns(sqlClient, selections)) {
                return Reader.tuple(readers, null)
            }
            return Reader.tuple(readers, tupleCreator)
        }
        return when (size) {
            1 -> createSingleReader(sqlClient, selections[0])
            2 -> Reader.tuple(
                createSingleReader(sqlClient, selections[0]),
                createSingleReader(sqlClient, selections[1])
            )
            3 -> Reader.tuple(
                createSingleReader(sqlClient, selections[0]),
                createSingleReader(sqlClient, selections[1]),
                createSingleReader(sqlClient, selections[2])
            )
            4 -> Reader.tuple(
                createSingleReader(sqlClient, selections[0]),
                createSingleReader(sqlClient, selections[1]),
                createSingleReader(sqlClient, selections[2]),
                createSingleReader(sqlClient, selections[3])
            )
            5 -> Reader.tuple(
                createSingleReader(sqlClient, selections[0]),
                createSingleReader(sqlClient, selections[1]),
                createSingleReader(sqlClient, selections[2]),
                createSingleReader(sqlClient, selections[3]),
                createSingleReader(sqlClient, selections[4])
            )
            6 -> Reader.tuple(
                createSingleReader(sqlClient, selections[0]),
                createSingleReader(sqlClient, selections[1]),
                createSingleReader(sqlClient, selections[2]),
                createSingleReader(sqlClient, selections[3]),
                createSingleReader(sqlClient, selections[4]),
                createSingleReader(sqlClient, selections[5])
            )
            7 -> Reader.tuple(
                createSingleReader(sqlClient, selections[0]),
                createSingleReader(sqlClient, selections[1]),
                createSingleReader(sqlClient, selections[2]),
                createSingleReader(sqlClient, selections[3]),
                createSingleReader(sqlClient, selections[4]),
                createSingleReader(sqlClient, selections[5]),
                createSingleReader(sqlClient, selections[6])
            )
            8 -> Reader.tuple(
                createSingleReader(sqlClient, selections[0]),
                createSingleReader(sqlClient, selections[1]),
                createSingleReader(sqlClient, selections[2]),
                createSingleReader(sqlClient, selections[3]),
                createSingleReader(sqlClient, selections[4]),
                createSingleReader(sqlClient, selections[5]),
                createSingleReader(sqlClient, selections[6]),
                createSingleReader(sqlClient, selections[7])
            )
            9 -> Reader.tuple(
                createSingleReader(sqlClient, selections[0]),
                createSingleReader(sqlClient, selections[1]),
                createSingleReader(sqlClient, selections[2]),
                createSingleReader(sqlClient, selections[3]),
                createSingleReader(sqlClient, selections[4]),
                createSingleReader(sqlClient, selections[5]),
                createSingleReader(sqlClient, selections[6]),
                createSingleReader(sqlClient, selections[7]),
                createSingleReader(sqlClient, selections[8])
            )
            else -> throw IllegalArgumentException("The selection count must between 1 and 9")
        }
    }

    @JvmStatic
    fun createFetcherReader(sqlClient: JSqlClientImplementor, fetcher: Fetcher<*>): Reader<*> {
        val type = fetcher.immutableType
        if (type.isEmbeddable) {
            return createDynamicEmbeddableReader(sqlClient, type, fetcher)
        }
        val creator = DynamicEntityReaderCreator(sqlClient, type)
        creator.visit(fetcher)
        return creator.create()
    }

    private class DynamicEntityReaderCreator(
        private val sqlClient: JSqlClientImplementor,
        type: ImmutableType,
    ) : JoinFetchFieldVisitor(sqlClient) {

        private var args: Args = Args(type)

        override fun enter(field: Field): Any? {
            val parentArgs = args
            args = Args(field.prop.targetType!!)
            return parentArgs
        }

        override fun leave(field: Field, enterValue: Any?) {
            val parentArgs = enterValue as Args
            val subReader = args.create(sqlClient)
            parentArgs.set(field.prop, subReader)
            args = parentArgs
        }

        override fun enterTypeBranch(branchType: ImmutableType): Any? {
            val parentArgs = args
            args = Args(branchType)
            return parentArgs
        }

        override fun leaveTypeBranch(branchType: ImmutableType, enterValue: Any?) {
            val parentArgs = enterValue as Args
            parentArgs.addTypeBranchReader(args.createTypeBranchReader())
            args = parentArgs
        }

        override fun visit(field: Field, depth: Int) {
            val prop = field.prop
            if (!prop.isId && (prop.hasStorage() || prop.sqlTemplate != null)) {
                val subReader =
                    if (prop.isEmbedded(EmbeddedLevel.SCALAR)) {
                        createDynamicEmbeddableReader(sqlClient, prop.targetType!!, field.childFetcher)
                    } else {
                        sqlClient.getReader(prop)
                    }
                if (subReader != null) {
                    args.set(prop, subReader)
                }
            }
            if (prop.dependencies.isNotEmpty()) {
                args.show(prop)
            }
            if (field.isImplicit) {
                args.hide(prop)
            }
        }

        fun create(): Reader<*> = args.create(sqlClient)

        private class Args(private val type: ImmutableType) {

            private var nonIdReaderMap: MutableMap<ImmutableProp, Reader<*>> = Collections.emptyMap()

            private var shownPropIds: MutableList<PropId>? = null

            private var hiddenPropIds: MutableList<PropId>? = null

            private var typeBranchReaders: MutableList<ObjectReader.TypeBranchReader>? = null

            fun set(prop: ImmutableProp, reader: Reader<*>) {
                if (nonIdReaderMap.isEmpty()) {
                    nonIdReaderMap = LinkedHashMap()
                }
                nonIdReaderMap[prop] = reader
            }

            fun show(prop: ImmutableProp) {
                var list = shownPropIds
                if (list == null) {
                    list = ArrayList()
                    shownPropIds = list
                }
                list.add(prop.id)
            }

            fun hide(prop: ImmutableProp) {
                var list = hiddenPropIds
                if (list == null) {
                    list = ArrayList()
                    hiddenPropIds = list
                }
                list.add(prop.id)
            }

            fun addTypeBranchReader(typeBranchReader: ObjectReader.TypeBranchReader) {
                var list = typeBranchReaders
                if (list == null) {
                    list = ArrayList()
                    typeBranchReaders = list
                }
                list.add(typeBranchReader)
            }

            fun create(sqlClient: JSqlClientImplementor): ObjectReader =
                ObjectReader(
                    type,
                    sqlClient.getReader(type.idProp)!!,
                    nonIdReaderMap,
                    ObjectReader.discriminatorReader(sqlClient, type),
                    typeBranchReaders,
                    shownPropIds,
                    hiddenPropIds
                )

            fun createTypeBranchReader(): ObjectReader.TypeBranchReader =
                ObjectReader.TypeBranchReader(
                    type,
                    nonIdReaderMap,
                    shownPropIds,
                    hiddenPropIds
                )
        }
    }
}

private fun createSingleReader(sqlClient: JSqlClientImplementor, selection: Selection<*>): Reader<*> {
    if (selection is TableSelection) {
        return sqlClient.getReader(selection.immutableType)!!
    }
    if (selection is Table<*>) {
        return sqlClient.getReader(selection.immutableType)!!
    }
    if (selection is FetcherSelection<*>) {
        val metadata = selection.dtoMetadata
        if (metadata != null) {
            return sqlClient.getViewReader(metadata)!!
        }
        return Readers.createFetcherReader(sqlClient, selection.fetcher)
    }
    val unwrapped: ExpressionImplementor<*> =
        AbstractTypedEmbeddedPropExpression.unwrap<ExpressionImplementor<*>>(selection)
    if (unwrapped is PropExpression<*>) {
        val prop = (unwrapped as PropExpressionImplementor<*>).prop
        if (prop.isScalar(TargetLevel.ENTITY) && !prop.isEmbedded(EmbeddedLevel.SCALAR)) {
            return sqlClient.getReader(prop)!!
        }
    }
    return sqlClient.getReader(unwrapped.type)!!
}

private fun createDynamicEmbeddableReader(
    sqlClient: JSqlClientImplementor,
    type: ImmutableType,
    fetcher: Fetcher<*>?,
): Reader<*> {
    val props = ArrayList<ImmutableProp>(type.props.size)
    val readers = ArrayList<Reader<*>>(type.props.size)
    var shownPropIds: MutableList<PropId>? = null
    var hiddenPropIds: MutableList<PropId>? = null
    if (fetcher == null) {
        for (prop in type.props.values) {
            val reader: Reader<*>?
            if (prop.isEmbedded(EmbeddedLevel.SCALAR)) {
                reader = createDynamicEmbeddableReader(sqlClient, prop.targetType!!, null)
            } else if (!prop.isFormula) {
                assert(prop.sqlTemplate == null) // SQL formula is not supported by embeddable
                reader = sqlClient.getReader(prop)
            } else {
                reader = null
            }
            if (reader != null) {
                props.add(prop)
                readers.add(reader)
            }
        }
    } else {
        for (field in fetcher.fieldMap.values) {
            val prop = field.prop
            val reader: Reader<*>?
            if (prop.isEmbedded(EmbeddedLevel.SCALAR)) {
                reader = createDynamicEmbeddableReader(sqlClient, prop.targetType!!, field.childFetcher)
            } else if (!prop.isFormula) {
                assert(prop.sqlTemplate == null) // SQL formula is not supported by embeddable
                reader = sqlClient.getReader(prop)
            } else {
                reader = null
            }
            if (reader != null) {
                props.add(prop)
                readers.add(reader)
            }
            if (prop.dependencies.isNotEmpty()) {
                if (shownPropIds == null) {
                    shownPropIds = ArrayList()
                }
                shownPropIds.add(prop.id)
            }
            if (field.isImplicit) {
                if (hiddenPropIds == null) {
                    hiddenPropIds = ArrayList()
                }
                hiddenPropIds.add(prop.id)
            }
        }
    }
    return DynamicEmbeddedReader(type, props, readers, shownPropIds, hiddenPropIds)
}
