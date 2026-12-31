package org.babyfish.jimmer.sql.ast.table.spi
import kotlin.jvm.JvmStatic

class BaseTableSelectionLayout private constructor(
    private val kinds: Array<BaseTableSelectionKind>
) {

    operator fun get(index: Int): BaseTableSelectionKind = kinds[index]

    fun append(kind: BaseTableSelectionKind): BaseTableSelectionLayout {
        val newKinds = Array(kinds.size + 1) { index ->
            if (index < kinds.size) kinds[index] else kind
        }
        return BaseTableSelectionLayout(newKinds)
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
