package org.babyfish.jimmer.sql.ast.impl.base

import org.babyfish.jimmer.sql.JoinType
import org.babyfish.jimmer.sql.ast.Selection
import org.babyfish.jimmer.sql.ast.impl.query.TypedBaseQueryImplementor
import org.babyfish.jimmer.sql.ast.impl.table.JWeakJoinLambdaFactory
import org.babyfish.jimmer.sql.ast.impl.table.TableUtils
import org.babyfish.jimmer.sql.ast.impl.table.WeakJoinHandle
import org.babyfish.jimmer.sql.ast.table.BaseTable
import org.babyfish.jimmer.sql.ast.table.RecursiveRef
import org.babyfish.jimmer.sql.ast.table.Table
import org.babyfish.jimmer.sql.ast.table.WeakJoin
import org.babyfish.jimmer.sql.ast.table.base.BaseTable1
import org.babyfish.jimmer.sql.ast.table.base.BaseTable2
import org.babyfish.jimmer.sql.ast.table.base.BaseTable3
import org.babyfish.jimmer.sql.ast.table.base.BaseTable4
import org.babyfish.jimmer.sql.ast.table.base.BaseTable5
import org.babyfish.jimmer.sql.ast.table.base.BaseTable6
import org.babyfish.jimmer.sql.ast.table.base.BaseTable7
import org.babyfish.jimmer.sql.ast.table.base.BaseTable8
import org.babyfish.jimmer.sql.ast.table.base.BaseTable9
import org.babyfish.jimmer.sql.ast.table.spi.AbstractTypedTable
import org.babyfish.jimmer.sql.ast.table.spi.BaseTableFactory
import org.babyfish.jimmer.sql.ast.table.spi.BaseTableSelectionLayout
import org.babyfish.jimmer.sql.ast.table.spi.TableLike

class BaseTableSymbols private constructor() {

    companion object {

        @JvmStatic
        fun contains(table1: TableLike<*>, table2: BaseTableSymbol): Boolean =
            contains0(table1, table2)

        private fun contains0(table1: TableLike<*>, table2: TableLike<*>): Boolean {
            if (table1 === table2) {
                return true
            }
            if (table1 is Table<*> && table2 is Table<*>) {
                return AbstractTypedTable.__refEquals(table1, table2)
            }
            val parentTable2 = TableUtils.parent(table2)
            return if (parentTable2 != null) contains0(table1, parentTable2) else false
        }

        @JvmStatic
        fun of(
            query: TypedBaseQueryImplementor<*>,
            selections: List<Selection<*>>,
            selectionLayout: BaseTableSelectionLayout?,
            kind: BaseTableKind
        ): BaseTableSymbol =
            of(query, selections, selectionLayout, kind, null)

        @JvmStatic
        fun of(
            query: TypedBaseQueryImplementor<*>,
            selections: List<Selection<*>>,
            selectionLayout: BaseTableSelectionLayout?,
            kind: BaseTableKind,
            baseTableFactory: BaseTableFactory<*, *>?
        ): BaseTableSymbol {
            if (baseTableFactory != null) {
                return Projected(query, selections, selectionLayout, kind, baseTableFactory)
            }
            return when (selections.size) {
                1 -> Table1<Selection<*>>(query, selections, selectionLayout, kind)
                2 -> Table2<Selection<*>, Selection<*>>(query, selections, selectionLayout, kind)
                3 -> Table3<Selection<*>, Selection<*>, Selection<*>>(query, selections, selectionLayout, kind)
                4 -> Table4<Selection<*>, Selection<*>, Selection<*>, Selection<*>>(query, selections, selectionLayout, kind)
                5 -> Table5<Selection<*>, Selection<*>, Selection<*>, Selection<*>, Selection<*>>(query, selections, selectionLayout, kind)
                6 -> Table6<Selection<*>, Selection<*>, Selection<*>, Selection<*>, Selection<*>, Selection<*>>(query, selections, selectionLayout, kind)
                7 -> Table7<Selection<*>, Selection<*>, Selection<*>, Selection<*>, Selection<*>, Selection<*>, Selection<*>>(query, selections, selectionLayout, kind)
                8 -> Table8<Selection<*>, Selection<*>, Selection<*>, Selection<*>, Selection<*>, Selection<*>, Selection<*>, Selection<*>>(query, selections, selectionLayout, kind)
                9 -> Table9<Selection<*>, Selection<*>, Selection<*>, Selection<*>, Selection<*>, Selection<*>, Selection<*>, Selection<*>, Selection<*>>(query, selections, selectionLayout, kind)
                else -> throw IllegalArgumentException("Illegal selection count: " + selections.size)
            }
        }

        @JvmStatic
        fun of(
            base: BaseTableSymbol,
            parent: TableLike<*>?,
            handle: WeakJoinHandle?,
            joinType: JoinType
        ): BaseTableSymbol =
            of(base, parent, handle, joinType, null)

        @JvmStatic
        fun of(
            recursiveRef: RecursiveRef<*>,
            parent: TableLike<*>?,
            handle: WeakJoinHandle?,
            joinType: JoinType
        ): BaseTableSymbol {
            val recursive =
                BaseTableProxies.resolve(baseTableOf(recursiveRef)) as BaseTableSymbol
            return of(recursive, parent, handle, joinType, recursive)
        }

        @JvmStatic
        fun of(
            base: BaseTableSymbol,
            parent: TableLike<*>?,
            handle: WeakJoinHandle?,
            joinType: JoinType,
            recursive: BaseTableSymbol?
        ): BaseTableSymbol {
            if (base.baseTableFactory != null) {
                return Projected(base, parent, handle, joinType, recursive)
            }
            return when (base.selections.size) {
                1 -> Table1<Selection<*>>(base, parent, handle, joinType, recursive)
                2 -> Table2<Selection<*>, Selection<*>>(base, parent, handle, joinType, recursive)
                3 -> Table3<Selection<*>, Selection<*>, Selection<*>>(base, parent, handle, joinType, recursive)
                4 -> Table4<Selection<*>, Selection<*>, Selection<*>, Selection<*>>(base, parent, handle, joinType, recursive)
                5 -> Table5<Selection<*>, Selection<*>, Selection<*>, Selection<*>, Selection<*>>(base, parent, handle, joinType, recursive)
                6 -> Table6<Selection<*>, Selection<*>, Selection<*>, Selection<*>, Selection<*>, Selection<*>>(base, parent, handle, joinType, recursive)
                7 -> Table7<Selection<*>, Selection<*>, Selection<*>, Selection<*>, Selection<*>, Selection<*>, Selection<*>>(base, parent, handle, joinType, recursive)
                8 -> Table8<Selection<*>, Selection<*>, Selection<*>, Selection<*>, Selection<*>, Selection<*>, Selection<*>, Selection<*>>(base, parent, handle, joinType, recursive)
                9 -> Table9<Selection<*>, Selection<*>, Selection<*>, Selection<*>, Selection<*>, Selection<*>, Selection<*>, Selection<*>, Selection<*>>(base, parent, handle, joinType, recursive)
                else -> throw IllegalArgumentException("Illegal selection count: " + base.selections.size)
            }
        }

        @JvmStatic
        fun <B : TableLike<*>> recursive(baseTable: B): RecursiveRef<B> =
            RecursiveRefImpl(baseTable)

        @JvmStatic
        @Suppress("UNCHECKED_CAST")
        fun <B : TableLike<*>> baseTableOf(recursiveRef: RecursiveRef<B>): B {
            if (recursiveRef !is RecursiveRefImpl<*>) {
                throw IllegalArgumentException("Unexpected " + RecursiveRef::class.java.name)
            }
            return (recursiveRef as RecursiveRefImpl<B>).baseTable
        }
    }

    private class Projected : AbstractBaseTableSymbol {

        constructor(
            query: TypedBaseQueryImplementor<*>,
            selections: List<Selection<*>>,
            selectionLayout: BaseTableSelectionLayout?,
            kind: BaseTableKind,
            baseTableFactory: BaseTableFactory<*, *>
        ) : super(query, selections, selectionLayout, kind, baseTableFactory)

        constructor(
            base: BaseTableSymbol,
            parent: TableLike<*>?,
            handle: WeakJoinHandle?,
            joinType: JoinType,
            recursive: BaseTableSymbol?
        ) : super(base, parent, handle, joinType, recursive)

        override fun query(query: TypedBaseQueryImplementor<*>): AbstractBaseTableSymbol =
            Projected(
                query,
                selections,
                selectionLayout,
                kind,
                baseTableFactory!!
            )

        override fun toString(): String =
            "BaseTable" + suffix() + "{" +
                "factory=" + baseTableFactory +
                (if (parent != null) ",parent=$parent" else "") +
                '}'
    }

    private class RecursiveRefImpl<B : TableLike<*>>(
        val baseTable: B
    ) : RecursiveRef<B>

    private class Table1<S1 : Selection<*>> : AbstractBaseTableSymbol, BaseTable1<S1> {

        constructor(
            query: TypedBaseQueryImplementor<*>,
            selections: List<Selection<*>>,
            selectionLayout: BaseTableSelectionLayout?,
            kind: BaseTableKind
        ) : super(query, selections, selectionLayout, kind, null)

        constructor(
            base: BaseTableSymbol,
            parent: TableLike<*>?,
            handle: WeakJoinHandle?,
            joinType: JoinType,
            recursive: BaseTableSymbol?
        ) : super(base, parent, handle, joinType, recursive)

        override val _1: S1
            get() = selections[0] as S1

        override fun query(query: TypedBaseQueryImplementor<*>): Table1<S1> =
            Table1(
                query,
                wrapSelections(selections, BaseTableProxies.resolve(query.asBaseTable())),
                selectionLayout,
                kind
            )

        @Suppress("UNCHECKED_CAST")
        override fun <TT : BaseTable> weakJoin(
            targetBaseTable: TT,
            joinType: JoinType,
            weakJoinLambda: WeakJoin<BaseTable1<S1>, TT>
        ): TT {
            val lambda = JWeakJoinLambdaFactory.get(weakJoinLambda)
            val handle = WeakJoinHandle.of(
                lambda,
                true,
                true,
                weakJoinLambda as WeakJoin<TableLike<*>, TableLike<*>>
            )
            return BaseTableSymbols.of(
                targetBaseTable as BaseTableSymbol,
                this,
                handle,
                joinType,
                null
            ) as TT
        }

        @Suppress("UNCHECKED_CAST")
        override fun <TT : BaseTable, WJ : WeakJoin<BaseTable1<S1>, TT>> weakJoin(
            targetBaseTable: TT,
            weakJoinType: Class<WJ>,
            joinType: JoinType
        ): TT {
            val handle = WeakJoinHandle.of(weakJoinType)
            return BaseTableSymbols.of(
                targetBaseTable as BaseTableSymbol,
                this,
                handle,
                joinType,
                null
            ) as TT
        }

        override fun toString(): String =
            "BaseTable1" + suffix() + "{" +
                "_1=" + selections[0] +
                (if (parent != null) ",parent=$parent" else "") +
                '}'
    }

    private class Table2<S1 : Selection<*>, S2 : Selection<*>> :
        AbstractBaseTableSymbol, BaseTable2<S1, S2> {

        constructor(
            query: TypedBaseQueryImplementor<*>,
            selections: List<Selection<*>>,
            selectionLayout: BaseTableSelectionLayout?,
            kind: BaseTableKind
        ) : super(query, selections, selectionLayout, kind, null)

        constructor(
            base: BaseTableSymbol,
            parent: TableLike<*>?,
            handle: WeakJoinHandle?,
            joinType: JoinType,
            recursive: BaseTableSymbol?
        ) : super(base, parent, handle, joinType, recursive)

        override val _1: S1
            get() = selections[0] as S1

        override val _2: S2
            get() = selections[1] as S2

        override fun query(query: TypedBaseQueryImplementor<*>): Table2<S1, S2> =
            Table2(
                query,
                wrapSelections(selections, BaseTableProxies.resolve(query.asBaseTable())),
                selectionLayout,
                kind
            )

        @Suppress("UNCHECKED_CAST")
        override fun <TT : BaseTable> weakJoin(
            targetBaseTable: TT,
            joinType: JoinType,
            weakJoinLambda: WeakJoin<BaseTable2<S1, S2>, TT>
        ): TT {
            val lambda = JWeakJoinLambdaFactory.get(weakJoinLambda)
            val handle = WeakJoinHandle.of(
                lambda,
                true,
                true,
                weakJoinLambda as WeakJoin<TableLike<*>, TableLike<*>>
            )
            return BaseTableSymbols.of(
                targetBaseTable as BaseTableSymbol,
                this,
                handle,
                joinType,
                null
            ) as TT
        }

        @Suppress("UNCHECKED_CAST")
        override fun <TT : BaseTable, WJ : WeakJoin<BaseTable2<S1, S2>, TT>> weakJoin(
            targetBaseTable: TT,
            weakJoinType: Class<WJ>,
            joinType: JoinType
        ): TT {
            val handle = WeakJoinHandle.of(weakJoinType)
            return BaseTableSymbols.of(
                targetBaseTable as BaseTableSymbol,
                this,
                handle,
                joinType,
                null
            ) as TT
        }

        override fun toString(): String =
            "BaseTable2" + suffix() + "{" +
                "_1=" + selections[0] +
                ",_2=" + selections[1] +
                '}'
    }

    private class Table3<S1 : Selection<*>, S2 : Selection<*>, S3 : Selection<*>> :
        AbstractBaseTableSymbol, BaseTable3<S1, S2, S3> {

        constructor(
            query: TypedBaseQueryImplementor<*>,
            selections: List<Selection<*>>,
            selectionLayout: BaseTableSelectionLayout?,
            kind: BaseTableKind
        ) : super(query, selections, selectionLayout, kind, null)

        constructor(
            base: BaseTableSymbol,
            parent: TableLike<*>?,
            handle: WeakJoinHandle?,
            joinType: JoinType,
            recursive: BaseTableSymbol?
        ) : super(base, parent, handle, joinType, recursive)

        override val _1: S1
            get() = selections[0] as S1

        override val _2: S2
            get() = selections[1] as S2

        override val _3: S3
            get() = selections[2] as S3

        override fun query(query: TypedBaseQueryImplementor<*>): Table3<S1, S2, S3> =
            Table3(query, selections, selectionLayout, kind)

        @Suppress("UNCHECKED_CAST")
        override fun <TT : BaseTable> weakJoin(
            targetBaseTable: TT,
            joinType: JoinType,
            weakJoinLambda: WeakJoin<BaseTable3<S1, S2, S3>, TT>
        ): TT {
            val lambda = JWeakJoinLambdaFactory.get(weakJoinLambda)
            val handle = WeakJoinHandle.of(
                lambda,
                true,
                true,
                weakJoinLambda as WeakJoin<TableLike<*>, TableLike<*>>
            )
            return BaseTableSymbols.of(
                targetBaseTable as BaseTableSymbol,
                this,
                handle,
                joinType,
                null
            ) as TT
        }

        @Suppress("UNCHECKED_CAST")
        override fun <TT : BaseTable, WJ : WeakJoin<BaseTable3<S1, S2, S3>, TT>> weakJoin(
            targetBaseTable: TT,
            weakJoinType: Class<WJ>,
            joinType: JoinType
        ): TT {
            val handle = WeakJoinHandle.of(weakJoinType)
            return BaseTableSymbols.of(
                targetBaseTable as BaseTableSymbol,
                this,
                handle,
                joinType,
                null
            ) as TT
        }

        override fun toString(): String =
            "BaseTable3" + suffix() + "{" +
                "_1=" + selections[0] +
                ",_2=" + selections[1] +
                ",_3=" + selections[2] +
                '}'
    }

    private class Table4<
        S1 : Selection<*>,
        S2 : Selection<*>,
        S3 : Selection<*>,
        S4 : Selection<*>
        > : AbstractBaseTableSymbol, BaseTable4<S1, S2, S3, S4> {

        constructor(
            query: TypedBaseQueryImplementor<*>,
            selections: List<Selection<*>>,
            selectionLayout: BaseTableSelectionLayout?,
            kind: BaseTableKind
        ) : super(query, selections, selectionLayout, kind, null)

        constructor(
            base: BaseTableSymbol,
            parent: TableLike<*>?,
            handle: WeakJoinHandle?,
            joinType: JoinType,
            recursive: BaseTableSymbol?
        ) : super(base, parent, handle, joinType, recursive)

        override val _1: S1
            get() = selections[0] as S1

        override val _2: S2
            get() = selections[1] as S2

        override val _3: S3
            get() = selections[2] as S3

        override val _4: S4
            get() = selections[3] as S4

        override fun query(query: TypedBaseQueryImplementor<*>): Table4<S1, S2, S3, S4> =
            Table4(query, selections, selectionLayout, kind)

        @Suppress("UNCHECKED_CAST")
        override fun <TT : BaseTable> weakJoin(
            targetBaseTable: TT,
            joinType: JoinType,
            weakJoinLambda: WeakJoin<BaseTable4<S1, S2, S3, S4>, TT>
        ): TT {
            val lambda = JWeakJoinLambdaFactory.get(weakJoinLambda)
            val handle = WeakJoinHandle.of(
                lambda,
                true,
                true,
                weakJoinLambda as WeakJoin<TableLike<*>, TableLike<*>>
            )
            return BaseTableSymbols.of(
                targetBaseTable as BaseTableSymbol,
                this,
                handle,
                joinType,
                null
            ) as TT
        }

        @Suppress("UNCHECKED_CAST")
        override fun <TT : BaseTable, WJ : WeakJoin<BaseTable4<S1, S2, S3, S4>, TT>> weakJoin(
            targetBaseTable: TT,
            weakJoinType: Class<WJ>,
            joinType: JoinType
        ): TT {
            val handle = WeakJoinHandle.of(weakJoinType)
            return BaseTableSymbols.of(
                targetBaseTable as BaseTableSymbol,
                this,
                handle,
                joinType,
                null
            ) as TT
        }

        override fun toString(): String =
            "BaseTable4" + suffix() + "{" +
                "_1=" + selections[0] +
                ",_2=" + selections[1] +
                ",_3=" + selections[2] +
                ",_4=" + selections[3] +
                '}'
    }

    private class Table5<
        S1 : Selection<*>,
        S2 : Selection<*>,
        S3 : Selection<*>,
        S4 : Selection<*>,
        S5 : Selection<*>
        > : AbstractBaseTableSymbol, BaseTable5<S1, S2, S3, S4, S5> {

        constructor(
            query: TypedBaseQueryImplementor<*>,
            selections: List<Selection<*>>,
            selectionLayout: BaseTableSelectionLayout?,
            kind: BaseTableKind
        ) : super(query, selections, selectionLayout, kind, null)

        constructor(
            base: BaseTableSymbol,
            parent: TableLike<*>?,
            handle: WeakJoinHandle?,
            joinType: JoinType,
            recursive: BaseTableSymbol?
        ) : super(base, parent, handle, joinType, recursive)

        override val _1: S1
            get() = selections[0] as S1

        override val _2: S2
            get() = selections[1] as S2

        override val _3: S3
            get() = selections[2] as S3

        override val _4: S4
            get() = selections[3] as S4

        override val _5: S5
            get() = selections[4] as S5

        override fun query(query: TypedBaseQueryImplementor<*>): Table5<S1, S2, S3, S4, S5> =
            Table5(query, selections, selectionLayout, kind)

        @Suppress("UNCHECKED_CAST")
        override fun <TT : BaseTable> weakJoin(
            targetBaseTable: TT,
            joinType: JoinType,
            weakJoinLambda: WeakJoin<BaseTable5<S1, S2, S3, S4, S5>, TT>
        ): TT {
            val lambda = JWeakJoinLambdaFactory.get(weakJoinLambda)
            val handle = WeakJoinHandle.of(
                lambda,
                true,
                true,
                weakJoinLambda as WeakJoin<TableLike<*>, TableLike<*>>
            )
            return BaseTableSymbols.of(
                targetBaseTable as BaseTableSymbol,
                this,
                handle,
                joinType,
                null
            ) as TT
        }

        @Suppress("UNCHECKED_CAST")
        override fun <TT : BaseTable, WJ : WeakJoin<BaseTable5<S1, S2, S3, S4, S5>, TT>> weakJoin(
            targetBaseTable: TT,
            weakJoinType: Class<WJ>,
            joinType: JoinType
        ): TT {
            val handle = WeakJoinHandle.of(weakJoinType)
            return BaseTableSymbols.of(
                targetBaseTable as BaseTableSymbol,
                this,
                handle,
                joinType,
                null
            ) as TT
        }

        override fun toString(): String =
            "BaseTable5" + suffix() + "{" +
                "_1=" + selections[0] +
                ",_2=" + selections[1] +
                ",_3=" + selections[2] +
                ",_4=" + selections[3] +
                ",_5=" + selections[4] +
                '}'
    }

    private class Table6<
        S1 : Selection<*>,
        S2 : Selection<*>,
        S3 : Selection<*>,
        S4 : Selection<*>,
        S5 : Selection<*>,
        S6 : Selection<*>
        > : AbstractBaseTableSymbol, BaseTable6<S1, S2, S3, S4, S5, S6> {

        constructor(
            query: TypedBaseQueryImplementor<*>,
            selections: List<Selection<*>>,
            selectionLayout: BaseTableSelectionLayout?,
            kind: BaseTableKind
        ) : super(query, selections, selectionLayout, kind, null)

        constructor(
            base: BaseTableSymbol,
            parent: TableLike<*>?,
            handle: WeakJoinHandle?,
            joinType: JoinType,
            recursive: BaseTableSymbol?
        ) : super(base, parent, handle, joinType, recursive)

        override val _1: S1
            get() = selections[0] as S1

        override val _2: S2
            get() = selections[1] as S2

        override val _3: S3
            get() = selections[2] as S3

        override val _4: S4
            get() = selections[3] as S4

        override val _5: S5
            get() = selections[4] as S5

        override val _6: S6
            get() = selections[5] as S6

        override fun query(query: TypedBaseQueryImplementor<*>): Table6<S1, S2, S3, S4, S5, S6> =
            Table6(query, selections, selectionLayout, kind)

        @Suppress("UNCHECKED_CAST")
        override fun <TT : BaseTable> weakJoin(
            targetBaseTable: TT,
            joinType: JoinType,
            weakJoinLambda: WeakJoin<BaseTable6<S1, S2, S3, S4, S5, S6>, TT>
        ): TT {
            val lambda = JWeakJoinLambdaFactory.get(weakJoinLambda)
            val handle = WeakJoinHandle.of(
                lambda,
                true,
                true,
                weakJoinLambda as WeakJoin<TableLike<*>, TableLike<*>>
            )
            return BaseTableSymbols.of(
                targetBaseTable as BaseTableSymbol,
                this,
                handle,
                joinType,
                null
            ) as TT
        }

        @Suppress("UNCHECKED_CAST")
        override fun <TT : BaseTable, WJ : WeakJoin<BaseTable6<S1, S2, S3, S4, S5, S6>, TT>> weakJoin(
            targetBaseTable: TT,
            weakJoinType: Class<WJ>,
            joinType: JoinType
        ): TT {
            val handle = WeakJoinHandle.of(weakJoinType)
            return BaseTableSymbols.of(
                targetBaseTable as BaseTableSymbol,
                this,
                handle,
                joinType,
                null
            ) as TT
        }

        override fun toString(): String =
            "BaseTable6" + suffix() + "{" +
                "_1=" + selections[0] +
                ",_2=" + selections[1] +
                ",_3=" + selections[2] +
                ",_4=" + selections[3] +
                ",_5=" + selections[4] +
                ",_6=" + selections[5] +
                '}'
    }

    private class Table7<
        S1 : Selection<*>,
        S2 : Selection<*>,
        S3 : Selection<*>,
        S4 : Selection<*>,
        S5 : Selection<*>,
        S6 : Selection<*>,
        S7 : Selection<*>
        > : AbstractBaseTableSymbol, BaseTable7<S1, S2, S3, S4, S5, S6, S7> {

        constructor(
            query: TypedBaseQueryImplementor<*>,
            selections: List<Selection<*>>,
            selectionLayout: BaseTableSelectionLayout?,
            kind: BaseTableKind
        ) : super(query, selections, selectionLayout, kind, null)

        constructor(
            base: BaseTableSymbol,
            parent: TableLike<*>?,
            handle: WeakJoinHandle?,
            joinType: JoinType,
            recursive: BaseTableSymbol?
        ) : super(base, parent, handle, joinType, recursive)

        override val _1: S1
            get() = selections[0] as S1

        override val _2: S2
            get() = selections[1] as S2

        override val _3: S3
            get() = selections[2] as S3

        override val _4: S4
            get() = selections[3] as S4

        override val _5: S5
            get() = selections[4] as S5

        override val _6: S6
            get() = selections[5] as S6

        override val _7: S7
            get() = selections[6] as S7

        override fun query(query: TypedBaseQueryImplementor<*>): Table7<S1, S2, S3, S4, S5, S6, S7> =
            Table7(query, selections, selectionLayout, kind)

        @Suppress("UNCHECKED_CAST")
        override fun <TT : BaseTable> weakJoin(
            targetBaseTable: TT,
            joinType: JoinType,
            weakJoinLambda: WeakJoin<BaseTable7<S1, S2, S3, S4, S5, S6, S7>, TT>
        ): TT {
            val lambda = JWeakJoinLambdaFactory.get(weakJoinLambda)
            val handle = WeakJoinHandle.of(
                lambda,
                true,
                true,
                weakJoinLambda as WeakJoin<TableLike<*>, TableLike<*>>
            )
            return BaseTableSymbols.of(
                targetBaseTable as BaseTableSymbol,
                this,
                handle,
                joinType,
                null
            ) as TT
        }

        @Suppress("UNCHECKED_CAST")
        override fun <TT : BaseTable, WJ : WeakJoin<BaseTable7<S1, S2, S3, S4, S5, S6, S7>, TT>> weakJoin(
            targetBaseTable: TT,
            weakJoinType: Class<WJ>,
            joinType: JoinType
        ): TT {
            val handle = WeakJoinHandle.of(weakJoinType)
            return BaseTableSymbols.of(
                targetBaseTable as BaseTableSymbol,
                this,
                handle,
                joinType,
                null
            ) as TT
        }

        override fun toString(): String =
            "BaseTable7" + suffix() + "{" +
                "_1=" + selections[0] +
                ",_2=" + selections[1] +
                ",_3=" + selections[2] +
                ",_4=" + selections[3] +
                ",_5=" + selections[4] +
                ",_6=" + selections[5] +
                ",_7=" + selections[6] +
                '}'
    }

    private class Table8<
        S1 : Selection<*>,
        S2 : Selection<*>,
        S3 : Selection<*>,
        S4 : Selection<*>,
        S5 : Selection<*>,
        S6 : Selection<*>,
        S7 : Selection<*>,
        S8 : Selection<*>
        > : AbstractBaseTableSymbol, BaseTable8<S1, S2, S3, S4, S5, S6, S7, S8> {

        constructor(
            query: TypedBaseQueryImplementor<*>,
            selections: List<Selection<*>>,
            selectionLayout: BaseTableSelectionLayout?,
            kind: BaseTableKind
        ) : super(query, selections, selectionLayout, kind, null)

        constructor(
            base: BaseTableSymbol,
            parent: TableLike<*>?,
            handle: WeakJoinHandle?,
            joinType: JoinType,
            recursive: BaseTableSymbol?
        ) : super(base, parent, handle, joinType, recursive)

        override val _1: S1
            get() = selections[0] as S1

        override val _2: S2
            get() = selections[1] as S2

        override val _3: S3
            get() = selections[2] as S3

        override val _4: S4
            get() = selections[3] as S4

        override val _5: S5
            get() = selections[4] as S5

        override val _6: S6
            get() = selections[5] as S6

        override val _7: S7
            get() = selections[6] as S7

        override val _8: S8
            get() = selections[7] as S8

        override fun query(query: TypedBaseQueryImplementor<*>): Table8<S1, S2, S3, S4, S5, S6, S7, S8> =
            Table8(query, selections, selectionLayout, kind)

        @Suppress("UNCHECKED_CAST")
        override fun <TT : BaseTable> weakJoin(
            targetBaseTable: TT,
            joinType: JoinType,
            weakJoinLambda: WeakJoin<BaseTable8<S1, S2, S3, S4, S5, S6, S7, S8>, TT>
        ): TT {
            val lambda = JWeakJoinLambdaFactory.get(weakJoinLambda)
            val handle = WeakJoinHandle.of(
                lambda,
                true,
                true,
                weakJoinLambda as WeakJoin<TableLike<*>, TableLike<*>>
            )
            return BaseTableSymbols.of(
                targetBaseTable as BaseTableSymbol,
                this,
                handle,
                joinType,
                null
            ) as TT
        }

        @Suppress("UNCHECKED_CAST")
        override fun <TT : BaseTable, WJ : WeakJoin<BaseTable8<S1, S2, S3, S4, S5, S6, S7, S8>, TT>> weakJoin(
            targetBaseTable: TT,
            weakJoinType: Class<WJ>,
            joinType: JoinType
        ): TT {
            val handle = WeakJoinHandle.of(weakJoinType)
            return BaseTableSymbols.of(
                targetBaseTable as BaseTableSymbol,
                this,
                handle,
                joinType,
                null
            ) as TT
        }

        override fun toString(): String =
            "BaseTable8" + suffix() + "{" +
                "_1=" + selections[0] +
                ",_2=" + selections[1] +
                ",_3=" + selections[2] +
                ",_4=" + selections[3] +
                ",_5=" + selections[4] +
                ",_6=" + selections[5] +
                ",_7=" + selections[6] +
                ",_8=" + selections[7] +
                '}'
    }

    private class Table9<
        S1 : Selection<*>,
        S2 : Selection<*>,
        S3 : Selection<*>,
        S4 : Selection<*>,
        S5 : Selection<*>,
        S6 : Selection<*>,
        S7 : Selection<*>,
        S8 : Selection<*>,
        S9 : Selection<*>
        > : AbstractBaseTableSymbol, BaseTable9<S1, S2, S3, S4, S5, S6, S7, S8, S9> {

        constructor(
            query: TypedBaseQueryImplementor<*>,
            selections: List<Selection<*>>,
            selectionLayout: BaseTableSelectionLayout?,
            kind: BaseTableKind
        ) : super(query, selections, selectionLayout, kind, null)

        constructor(
            base: BaseTableSymbol,
            parent: TableLike<*>?,
            handle: WeakJoinHandle?,
            joinType: JoinType,
            recursive: BaseTableSymbol?
        ) : super(base, parent, handle, joinType, recursive)

        override val _1: S1
            get() = selections[0] as S1

        override val _2: S2
            get() = selections[1] as S2

        override val _3: S3
            get() = selections[2] as S3

        override val _4: S4
            get() = selections[3] as S4

        override val _5: S5
            get() = selections[4] as S5

        override val _6: S6
            get() = selections[5] as S6

        override val _7: S7
            get() = selections[6] as S7

        override val _8: S8
            get() = selections[7] as S8

        override val _9: S9
            get() = selections[8] as S9

        override fun query(query: TypedBaseQueryImplementor<*>): Table9<S1, S2, S3, S4, S5, S6, S7, S8, S9> =
            Table9(query, selections, selectionLayout, kind)

        @Suppress("UNCHECKED_CAST", "UNCHECKED_CAST")
        override fun <TT : BaseTable> weakJoin(
            targetBaseTable: TT,
            joinType: JoinType,
            weakJoinLambda: WeakJoin<BaseTable9<S1, S2, S3, S4, S5, S6, S7, S8, S9>, TT>
        ): TT {
            val lambda = JWeakJoinLambdaFactory.get(weakJoinLambda)
            val handle = WeakJoinHandle.of(
                lambda,
                true,
                true,
                weakJoinLambda as WeakJoin<TableLike<*>, TableLike<*>>
            )
            return BaseTableSymbols.of(
                targetBaseTable as BaseTableSymbol,
                this,
                handle,
                joinType,
                null
            ) as TT
        }

        @Suppress("UNCHECKED_CAST", "UNCHECKED_CAST")
        override fun <TT : BaseTable, WJ : WeakJoin<BaseTable9<S1, S2, S3, S4, S5, S6, S7, S8, S9>, TT>> weakJoin(
            targetBaseTable: TT,
            weakJoinType: Class<WJ>,
            joinType: JoinType
        ): TT {
            val handle = WeakJoinHandle.of(weakJoinType)
            return BaseTableSymbols.of(
                targetBaseTable as BaseTableSymbol,
                this,
                handle,
                joinType,
                null
            ) as TT
        }

        override fun toString(): String =
            "BaseTable9" + suffix() + "{" +
                "_1=" + selections[0] +
                ",_2=" + selections[1] +
                ",_3=" + selections[2] +
                ",_4=" + selections[3] +
                ",_5=" + selections[4] +
                ",_6=" + selections[5] +
                ",_7=" + selections[6] +
                ",_8=" + selections[7] +
                ",_9=" + selections[8] +
                '}'
    }
}
