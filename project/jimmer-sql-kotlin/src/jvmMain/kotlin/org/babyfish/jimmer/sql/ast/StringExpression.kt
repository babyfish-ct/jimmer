package org.babyfish.jimmer.sql.ast

import org.babyfish.jimmer.sql.ast.impl.CoalesceBuilder
import org.babyfish.jimmer.sql.ast.impl.Literals

interface StringExpression : ComparableExpression<String> {

    /**
     * Returns a LIKE predicate for the given pattern with default match mode.
     *
     * The pattern must not be null. The default match mode used is
     * [LikeMode.ANYWHERE], which matches the pattern anywhere in the value.
     *
     * @param pattern the pattern to match, must not be null
     * @return the LIKE predicate
     * @throws NullPointerException if the pattern is null
     */
    fun like(pattern: String): Predicate = like(pattern, LikeMode.ANYWHERE)

    /**
     * Returns a LIKE predicate if the given condition is true and pattern is not null or empty.
     * The LIKE predicate matches values that contain the given pattern anywhere in the value (LikeMode.ANYWHERE).
     *
     * @param condition the condition to check
     * @param pattern the pattern to match in the LIKE predicate, may be null
     * @return a LIKE predicate if the condition is true and pattern is not null or empty, null otherwise
     */
    fun likeIf(condition: Boolean, pattern: String?): Predicate? =
        if (condition && pattern != null && pattern.isNotEmpty()) like(pattern, LikeMode.ANYWHERE) else null

    /**
     * Returns a LIKE predicate if the given pattern is not null or empty.
     * The LIKE predicate matches values that contain the given pattern anywhere in the value (LikeMode.ANYWHERE).
     *
     * This is an overload of the [likeIf] method that passes a condition of true.
     *
     * @param pattern the pattern to match in the LIKE predicate, may be null
     * @return a LIKE predicate if the pattern is not null or empty, null otherwise
     */
    fun likeIf(pattern: String?): Predicate? = likeIf(true, pattern)

    /**
     * Returns a LIKE predicate with the given pattern and match mode.
     *
     * Neither the pattern nor match mode may be null.
     *
     * @param pattern the pattern to match, must not be null
     * @param likeMode the mode determining how to match the pattern, must not be null
     * @return the LIKE predicate
     * @throws NullPointerException if pattern or likeMode is null
     */
    fun like(pattern: String, likeMode: LikeMode): Predicate

    /**
     * Create `like` expression when the argument `condition` is true
     * and the argument `pattern` is neither null nor empty string.
     * @param condition The condition, if it is false, returns null directly,
     *                  otherwise check the other parameter `pattern`
     * @param pattern The pattern, If it is null or empty string, returns null directly,
     *                otherwise check the other parameter `condition`
     * @param likeMode The like mode which can be [LikeMode.ANYWHERE],
     *                  [LikeMode.START], [LikeMode.END] or [LikeMode.EXACT]
     * @return The `like` expression or null
     */
    fun likeIf(condition: Boolean, pattern: String?, likeMode: LikeMode): Predicate? =
        if (condition && pattern != null && pattern.isNotEmpty()) like(pattern, likeMode) else null

    /**
     * Create `like` expression when the argument `pattern` is neither null nor empty string.
     * @param pattern The pattern, If it is null or empty string, returns null directly,
     *                otherwise check create the expression
     * @param likeMode The like mode which can be [LikeMode.ANYWHERE],
     *                 [LikeMode.START], [LikeMode.END] or [LikeMode.EXACT]
     * @return The `like` expression or null
     */
    fun likeIf(pattern: String?, likeMode: LikeMode): Predicate? =
        likeIf(true, pattern, likeMode)

    /**
     * Returns a case-insensitive like predicate for the given pattern with default match mode.
     *
     * The pattern must not be null. The default match mode used is
     * [LikeMode.ANYWHERE], which matches the pattern anywhere in the value.
     *
     * @param pattern the pattern to match, must not be null
     * @return the case-insensitive LIKE predicate
     * @throws NullPointerException if the pattern is null
     */
    fun ilike(pattern: String): Predicate = ilike(pattern, LikeMode.ANYWHERE)

    /**
     * Create `case-insensitive like` expression when the argument `condition` is true
     * and the argument `pattern` is neither null nor empty string.
     * @param condition The condition, if it is false, returns null directly,
     *                  otherwise check the other parameter `pattern`
     * @param pattern The pattern, If it is null or empty string, returns null directly,
     *                otherwise check the other parameter `condition`
     * @return The `insensitively like` expression or null
     */
    fun ilikeIf(condition: Boolean, pattern: String?): Predicate? =
        if (condition && pattern != null && pattern.isNotEmpty()) ilike(pattern, LikeMode.ANYWHERE) else null

    /**
     * Create `case-insensitive like` expression when the argument `pattern` is neither null nor empty string.
     * @param pattern The pattern, If it is null or empty string, returns null directly,
     *                otherwise check create the expression
     * @return The `insensitively like` expression or null
     */
    fun ilikeIf(pattern: String?): Predicate? = ilikeIf(true, pattern)

    /**
     * Returns a case-insensitive LIKE predicate with the given pattern and match mode.
     *
     * Neither the pattern nor like mode may be null,
     * otherwise `NullPointerException` will be thrown.
     *
     * @param pattern the pattern to match in the LIKE predicate, must not be null
     * @param likeMode the mode determining how to match the pattern, must not be null
     * @return the case-insensitive LIKE predicate
     * @throws NullPointerException if `pattern` or `likeMode` is null
     */
    fun ilike(pattern: String, likeMode: LikeMode): Predicate

    /**
     * Create `insensitively like` expression when the argument `condition` is true
     * and the argument `pattern` is neither null nor empty string.
     * @param condition The condition, if it is false, returns null directly,
     *                  otherwise check the other parameter `pattern`
     * @param pattern The pattern, If it is null or empty string, returns null directly,
     *                otherwise check the other parameter `condition`
     * @param likeMode The like mode which can be [LikeMode.ANYWHERE],
     *                  [LikeMode.START], [LikeMode.END] or [LikeMode.EXACT]
     * @return The `insensitively like` expression or null
     */
    fun ilikeIf(condition: Boolean, pattern: String?, likeMode: LikeMode): Predicate? =
        if (condition && pattern != null && pattern.isNotEmpty()) ilike(pattern, likeMode) else null

    /**
     * Create `insensitively like` expression when the argument `pattern` is neither null nor empty string.
     * @param pattern The pattern, If it is null or empty string, returns null directly,
     *                otherwise check create the expression
     * @param likeMode The like mode which can be [LikeMode.ANYWHERE],
     *                 [LikeMode.START], [LikeMode.END] or [LikeMode.EXACT]
     * @return The `insensitively like` expression or null
     */
    fun ilikeIf(pattern: String?, likeMode: LikeMode): Predicate? =
        ilikeIf(true, pattern, likeMode)

    fun upper(): StringExpression

    fun lower(): StringExpression

    /**
     * Returns a string with leading and trailing whitespace removed.
     *
     * @return a trimmed version of this string expression
     */
    fun trim(): StringExpression

    /**
     * Returns a string with leading whitespace removed.
     *
     * @return a left-trimmed version of this string expression
     */
    fun ltrim(): StringExpression

    /**
     * Returns a string with trailing whitespace removed.
     *
     * @return a right-trimmed version of this string expression
     */
    fun rtrim(): StringExpression

    /**
     * Returns the length of the string.
     *
     * @return an expression representing the length of this string
     */
    fun length(): NumericExpression<Int>

    /**
     * Replaces all occurrences of a specified target string with a specified replacement string.
     *
     * @param target the string to be replaced
     * @param replacement the string to replace all occurrences of target
     * @return a new string expression with all occurrences of target replaced by replacement
     */
    fun replace(target: String, replacement: String): StringExpression

    /**
     * Returns a string with characters in reverse order.
     * For example, reverse("SQL Tutorial") returns "lairotuT LQS".
     *
     * @return a new string expression with all characters in reverse order
     */
    fun reverse(): StringExpression

    /**
     * Left-pads a string with a specified pad string to a certain length.
     * If the original string is longer than the specified length, the result is truncated.
     *
     * @param length the desired length of the output string
     * @param padString the string to use for padding
     * @return a left-padded string expression
     */
    fun lpad(length: Int, padString: String): StringExpression

    /**
     * Left-pads a string with a specified pad string to a certain length.
     * If the original string is longer than the specified length, the result is truncated.
     *
     * @param length the expression representing the desired length of the output string
     * @param padString the string to use for padding
     * @return a left-padded string expression
     */
    fun lpad(length: Expression<Int>, padString: String): StringExpression

    /**
     * Right-pads a string with a specified pad string to a certain length.
     * If the original string is longer than the specified length, the result is truncated.
     *
     * @param length the desired length of the output string
     * @param padString the string to use for padding
     * @return a right-padded string expression
     */
    fun rpad(length: Int, padString: String): StringExpression

    /**
     * Right-pads a string with a specified pad string to a certain length.
     * If the original string is longer than the specified length, the result is truncated.
     *
     * @param length the expression representing the desired length of the output string
     * @param padString the string to use for padding
     * @return a right-padded string expression
     */
    fun rpad(length: Expression<Int>, padString: String): StringExpression

    /**
     * Returns the position of the first occurrence of a substring in a string.
     * The position is 1-based (the first position is 1, not 0).
     * Returns 0 if the substring is not found.
     *
     * @param substring the substring to find
     * @return an expression representing the position of the substring
     */
    fun position(substring: String): NumericExpression<Int> =
        position(substring, null)

    /**
     * Returns the position of the first occurrence of a substring in a string,
     * starting the search at a specified position.
     * The position is 1-based (the first position is 1, not 0).
     * Returns 0 if the substring is not found.
     *
     * @param substring the substring to find
     * @param start the position to start the search from (1-based)
     * @return an expression representing the position of the substring
     */
    fun position(substring: String, start: Int): NumericExpression<Int> {
        if (start == 1) {
            return position(substring)
        }
        return position(substring, Literals.number(start))
    }

    /**
     * Returns the position of the first occurrence of a substring in a string,
     * starting the search at a specified position.
     * The position is 1-based (the first position is 1, not 0).
     * Returns 0 if the substring is not found.
     *
     * @param substring the substring to find
     * @param start the expression representing the position to start the search from (1-based)
     * @return an expression representing the position of the substring
     */
    fun position(substring: String, start: Expression<Int>?): NumericExpression<Int>

    /**
     * Returns the leftmost characters from a string.
     *
     * @param length the number of characters to extract
     * @return a string expression containing the leftmost characters
     */
    fun left(length: Int): StringExpression = left(Literals.number(length))

    /**
     * Returns the leftmost characters from a string.
     *
     * @param length an expression representing the number of characters to extract
     * @return a string expression containing the leftmost characters
     */
    fun left(length: Expression<Int>): StringExpression

    /**
     * Returns the rightmost characters from a string.
     *
     * @param length the number of characters to extract
     * @return a string expression containing the rightmost characters
     */
    fun right(length: Int): StringExpression = right(Literals.number(length))

    /**
     * Returns the rightmost characters from a string.
     *
     * @param length an expression representing the number of characters to extract
     * @return a string expression containing the rightmost characters
     */
    fun right(length: Expression<Int>): StringExpression

    fun concat(vararg others: String): StringExpression

    fun concat(vararg others: Expression<String>): StringExpression

    /**
     * Returns a substring starting from the specified position (1-based index).
     *
     * @param start the starting position (1-based index)
     * @return a substring of this string expression
     */
    fun substring(start: Int): StringExpression = substring(Literals.number(start), null)

    /**
     * Returns a substring starting from the specified position with the specified length.
     *
     * @param start the starting position (1-based index)
     * @param length the length of the substring
     * @return a substring of this string expression
     */
    fun substring(start: Int, length: Int): StringExpression =
        substring(Literals.number(start), Literals.number(length))

    /**
     * Returns a substring starting from the specified position (1-based index).
     *
     * @param start the starting position expression (1-based index)
     * @return a substring of this string expression
     */
    fun substring(start: Expression<Int>): StringExpression = substring(start, null)

    /**
     * Returns a substring starting from the specified position with the specified length.
     *
     * @param start the starting position expression (1-based index)
     * @param length the length expression of the substring
     * @return a substring of this string expression
     */
    fun substring(start: Expression<Int>, length: Expression<Int>?): StringExpression

    override fun coalesce(defaultValue: String): StringExpression

    override fun coalesce(defaultExpr: Expression<String>): StringExpression

    override fun coalesceBuilder(): CoalesceBuilder.Str
}
