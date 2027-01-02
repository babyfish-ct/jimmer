package org.babyfish.jimmer.sql.ast

import org.babyfish.jimmer.sql.ast.impl.CoalesceBuilder

interface ComparableExpression<T : Comparable<*>> : Expression<T> {

    /**
     * Create `less than` predicate
     *
     * @param other The right operand which cannot be null
     * @return `less than` predicate
     * @exception IllegalArgumentException The argument `other` is null
     */
    fun lt(other: Expression<T>): Predicate

    /**
     * Create `less than` predicate
     *
     * @param other The right operand which cannot be null
     * @return `less than` predicate
     * @exception IllegalArgumentException The argument `other` is null
     */
    fun lt(other: T): Predicate

    /**
     * Create `less than` predicate when certain conditions are met.
     * @param condition If this argument is true and the `other` is
     *                  neither null nor empty string, creates predicate;
     *                  otherwise, returns null
     * @param other The right operand which can be null. If it is null or empty string,
     *               returns null directly; otherwise, check if `condition`
     *               is true to decide whether to create predicate
     * @return `less than` predicate or null
     */
    fun ltIf(condition: Boolean, other: T?): Predicate? =
        if (condition && other != null && other != "") lt(other) else null

    /**
     * Create `less than` predicate when certain conditions are met.
     * @param other The right operand which can be null. If it is null or empty,
     *               returns null directly; otherwise, creates predicate
     * @return `less than` predicate or null
     */
    fun ltIf(other: T?): Predicate? = ltIf(true, other)

    /**
     * Create `less than or equal to` predicate
     *
     * @param other The right operand which cannot be null
     * @return `less than or equal to` predicate
     * @exception IllegalArgumentException The argument `other` is null
     */
    fun le(other: Expression<T>): Predicate

    /**
     * Create `less than or equal to` predicate
     *
     * @param other The right operand which cannot be null
     * @return `less than or equal to` predicate
     * @exception IllegalArgumentException The argument `other` is null
     */
    fun le(other: T): Predicate

    /**
     * Create `less than or equal to` predicate when certain conditions are met.
     * @param condition If this argument is true and the `other` is
     *                  neither null nor empty string, creates predicate;
     *                  otherwise, returns null
     * @param other The right operand which can be null. If it is null or empty string,
     *               returns null directly; otherwise, check if `condition`
     *               is true to decide whether to create predicate
     * @return `less than or equal to` predicate or null
     */
    fun leIf(condition: Boolean, other: T?): Predicate? =
        if (condition && other != null && other != "") le(other) else null

    /**
     * Create `less than or equal to` predicate when certain conditions are met.
     * @param other The right operand which can be null. If it is null or empty,
     *               returns null directly; otherwise, creates predicate
     * @return `less than or equal to` predicate or null
     */
    fun leIf(other: T?): Predicate? = leIf(true, other)

    /**
     * Create `greater than` predicate
     *
     * @param other The right operand which cannot be null
     * @return `greater than` predicate
     * @exception IllegalArgumentException The argument `other` is null
     */
    fun gt(other: Expression<T>): Predicate

    /**
     * Create `greater than` predicate
     *
     * @param other The right operand which cannot be null
     * @return `greater than` predicate
     * @exception IllegalArgumentException The argument `other` is null
     */
    fun gt(other: T): Predicate

    /**
     * Create `greater than` predicate when certain conditions are met.
     * @param condition If this argument is true and the `other` is
     *                  neither null nor empty string, creates predicate;
     *                  otherwise, returns null
     * @param other The right operand which can be null. If it is null or empty string,
     *               returns null directly; otherwise, check if `condition`
     *               is true to decide whether to create predicate
     * @return `greater than` predicate or null
     */
    fun gtIf(condition: Boolean, other: T?): Predicate? =
        if (condition && other != null && other != "") gt(other) else null

    /**
     * Create `greater than` predicate when certain conditions are met.
     * @param other The right operand which can be null. If it is null or empty,
     *               returns null directly; otherwise, creates predicate
     * @return `greater than` predicate or null
     */
    fun gtIf(other: T?): Predicate? = gtIf(true, other)

    /**
     * Create `greater than or equal to` predicate
     *
     * @param other The right operand which cannot be null
     * @return `greater than or equal to` predicate
     * @exception IllegalArgumentException The argument `other` is null
     */
    fun ge(other: Expression<T>): Predicate

    /**
     * Create `greater than or equal to` predicate
     *
     * @param other The right operand which cannot be null
     * @return `greater than or equal to` predicate
     * @exception IllegalArgumentException The argument `other` is null
     */
    fun ge(other: T): Predicate

    /**
     * Create `greater than or equal to` predicate when certain conditions are met.
     * @param condition If this argument is true and the `other` is
     *                  neither null nor empty string, creates predicate;
     *                  otherwise, returns null
     * @param other The right operand which can be null. If it is null or empty string,
     *               returns null directly; otherwise, check if `condition`
     *               is true to decide whether to create predicate
     * @return `greater than or equal to` predicate or null
     */
    fun geIf(condition: Boolean, other: T?): Predicate? =
        if (condition && other != null && other != "") ge(other) else null

    /**
     * Create `greater than or equal to` predicate when certain conditions are met.
     * @param other The right operand which can be null. If it is null or empty,
     *               returns null directly; otherwise, creates predicate
     * @return `greater than or equal to` predicate or null
     */
    fun geIf(other: T?): Predicate? = geIf(true, other)

    /**
     * Create `between` predicate
     *
     * @param min The min bound which cannot be null
     * @param max The max bound which cannot be null
     *
     * @return `between` predicate
     * @exception IllegalArgumentException The argument `min` or `max` is null
     */
    fun between(min: Expression<T>, max: Expression<T>): Predicate

    /**
     * Create `between` predicate
     *
     * @param min The min bound which cannot be null
     * @param max The max bound which cannot be null
     *
     * @return `between` predicate
     * @exception IllegalArgumentException The argument `min` or `max` is null
     */
    fun between(min: T, max: T): Predicate

    /**
     * Create `between`, `less than or equal to` or `greater than or equal to` predicate when certain conditions are met.
     *
     * - If `condition` is false, returns null directly
     * - If `condition` is true and both `min` and `max` are null or empty string, returns null directly
     * - If `condition` is true and only `min` is null or empty string, returns `le(max)`
     * - If `condition` is true and only `max` is null or empty string, returns `ge(min)`
     * - If `condition` is true and none of `min` and `max` is null or empty string, creates `between` predicate
     *
     * @param min The min bound which can be null
     * @param max The max bound which can be null
     * @return null, `between`, `less than or equal to` or `greater than or equal to` predicate
     */
    fun betweenIf(condition: Boolean, min: T?, max: T?): Predicate? {
        if (!condition) {
            return null
        }
        val noMin = min == null || min == ""
        val noMax = max == null || max == ""
        if (noMin && noMax) {
            return null
        }
        if (noMin) {
            return le(max!!)
        }
        if (noMax) {
            return ge(min!!)
        }
        return between(min!!, max!!)
    }

    /**
     * Create `between`, `less than or equal to` or `greater than or equal to` predicate when certain conditions are met.
     *
     * - If both `min` and `max` are null or empty string, returns null directly
     * - If only `min` is null or empty string, returns `le(max)`
     * - If only `max` is null or empty string, returns `ge(min)`
     * - If none of `min` and `max` is null or empty string, create `between` predicate
     *
     * @param min The min bound which can be null
     * @param max The max bound which can be null
     * @return null, `between`, `less than or equal to` or `greater than or equal to` predicate
     */
    fun betweenIf(min: T?, max: T?): Predicate? = betweenIf(true, min, max)

    /**
     * Create `not between` predicate
     *
     * @param min The min bound which cannot be null
     * @param max The max bound which cannot be null
     *
     * @return `not between` predicate
     * @exception IllegalArgumentException The argument `min` or `max` is null
     */
    fun notBetween(min: Expression<T>, max: Expression<T>): Predicate

    /**
     * Create `not between` predicate
     *
     * @param min The min bound which cannot be null
     * @param max The max bound which cannot be null
     *
     * @return `not between` predicate
     * @exception IllegalArgumentException The argument `min` or `max` is null
     */
    fun notBetween(min: T, max: T): Predicate

    /**
     * Create `not between`, `greater than` or `less than` predicate when certain conditions are met.
     *
     * - If `condition` is false, returns null directly
     * - If `condition` is true and both `min` and `max` are null or empty string, returns null directly
     * - If `condition` is true and only `min` is null or empty string, returns `gt(max)`
     * - If `condition` is true and only `max` is null or empty string, returns `lt(min)`
     * - If `condition` is true and none of `min` and `max` is null or empty string, creates `not between` predicate
     *
     * @param min The min bound which can be null
     * @param max The max bound which can be null
     * @return null, `between`, `greater than` or `less than` predicate
     */
    fun notBetweenIf(condition: Boolean, min: T?, max: T?): Predicate? {
        if (!condition) {
            return null
        }
        val noMin = min == null || min == ""
        val noMax = max == null || max == ""
        if (noMin && noMax) {
            return null
        }
        if (noMin) {
            return gt(max!!)
        }
        if (noMax) {
            return lt(min!!)
        }
        return notBetween(min!!, max!!)
    }

    /**
     * Create `not between`, `greater than` or `less than` predicate when certain conditions are met.
     *
     * - If both `min` and `max` are null or empty string, returns null directly
     * - If only `min` is null or empty string, returns `gt(max)`
     * - If only `max` is null or empty string, returns `lt(min)`
     * - If none of `min` and `max` is null or empty string, creates `not between` predicate
     *
     * @param min The min bound which can be null
     * @param max The max bound which can be null
     * @return null, `between`, `greater than` or `less than` predicate
     */
    fun notBetweenIf(min: T?, max: T?): Predicate? = notBetweenIf(true, min, max)

    fun min(): ComparableExpression<T>

    fun max(): ComparableExpression<T>

    override fun coalesce(defaultValue: T): ComparableExpression<T>

    override fun coalesce(defaultExpr: Expression<T>): ComparableExpression<T>

    override fun coalesceBuilder(): CoalesceBuilder.Cmp<T>
}
