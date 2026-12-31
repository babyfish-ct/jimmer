package org.babyfish.jimmer.sql.ast.table.spi

import java.util.Arrays

class BaseTableSelectionLayout private constructor(
    private val kinds: Array<BaseTableSelectionKind>
) {

    operator fun get(index: Int): BaseTableSelectionKind = kinds[index]

    fun append(kind: BaseTableSelectionKind): BaseTableSelectionLayout {
        val kinds = Arrays.copyOf(this.kinds, this.kinds.size + 1)
        kinds[this.kinds.size] = kind
        return BaseTableSelectionLayout(kinds)
    }

    companion object {

        private val SINGLE_ITEM_LAYOUTS = arrayOf(
            BaseTableSelectionLayout(arrayOf(BaseTableSelectionKind.NON_NULL_TABLE)),
            BaseTableSelectionLayout(arrayOf(BaseTableSelectionKind.NULLABLE_TABLE)),
            BaseTableSelectionLayout(arrayOf(BaseTableSelectionKind.NON_NULL_EXPRESSION)),
            BaseTableSelectionLayout(arrayOf(BaseTableSelectionKind.NULLABLE_EXPRESSION))
        )

        @JvmStatic
        fun of(kind: BaseTableSelectionKind): BaseTableSelectionLayout =
            SINGLE_ITEM_LAYOUTS[kind.ordinal]

        @JvmStatic
        fun of(vararg kinds: BaseTableSelectionKind): BaseTableSelectionLayout {
            if (kinds.size == 1) {
                return of(kinds[0])
            }
            return BaseTableSelectionLayout(arrayOf(*kinds))
        }
    }
}
