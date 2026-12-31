package org.babyfish.jimmer.sql.ast.impl

class ExpressionPrecedences private constructor() {

    companion object {

        /*
         * 1 ~ (Bitwise NOT)
         * 2 * (Multiplication), / (Division), % (Modulus)
         * 3 + (Positive), - (Negative), + (Addition), + (Concatenation), - (Subtraction), & (Bitwise AND), ^ (Bitwise Exclusive OR), | (Bitwise OR)
         * 4 =, >, <, >=, <=, <>, !=, !>, !< (Comparison operators)
         * 5 NOT
         * 6 AND
         * 7 OR
         */
        const val TIMES = 2

        const val PLUS = 3

        const val COMPARISON = 4

        const val NOT = 5

        const val AND = 6

        const val OR = 7
    }
}
