package org.babyfish.jimmer.meta

import org.babyfish.jimmer.runtime.ImmutableSpi

private open class NativeTypedPropBase<S, T>(
    protected val prop: ImmutableProp
) : TypedProp<S, T> {
    override fun unwrap(): ImmutableProp = prop

    override fun isLoaded(immutable: Any?): Boolean =
        immutable == null || (immutable as ImmutableSpi).__isLoaded(prop.id)

    override fun toString(): String = prop.toString()
}

private open class NativeScalarBase<S, T>(
    prop: ImmutableProp,
    protected val desc: Boolean = false,
    protected val nullsFirst: Boolean = false,
    protected val nullsLast: Boolean = false
) : NativeTypedPropBase<S, T>(prop), TypedProp.Scalar<S, T> {

    init {
        if (prop.category != ImmutablePropCategory.SCALAR) {
            throw IllegalArgumentException("\"$prop\" is not scalar property")
        }
    }

    override fun asc(): TypedProp.Scalar<S, T> =
        if (!desc) this else create(false, nullsFirst, nullsLast)

    override fun desc(): TypedProp.Scalar<S, T> =
        if (desc) this else create(true, nullsFirst, nullsLast)

    override fun nullsFirst(): TypedProp.Scalar<S, T> =
        if (nullsFirst) this else create(desc, true, false)

    override fun nullsLast(): TypedProp.Scalar<S, T> =
        if (nullsLast) this else create(desc, false, true)

    override val isDesc: Boolean get() = desc
    override val isNullsFirst: Boolean get() = nullsFirst
    override val isNullsLast: Boolean get() = nullsLast

    protected open fun create(desc: Boolean, nullsFirst: Boolean, nullsLast: Boolean): NativeScalarBase<S, T> =
        NativeScalarBase(prop, desc, nullsFirst, nullsLast)

    override fun toString(): String {
        val builder = StringBuilder(super.toString())
        if (desc) builder.append(" desc")
        if (nullsFirst) builder.append(" nullsFirst")
        if (nullsLast) builder.append(" nullLast")
        return builder.toString()
    }
}

private open class NativeScalarNonNull<S, T>(prop: ImmutableProp) :
    NativeScalarBase<S, T>(nonNull(prop)), TypedProp.Scalar.NonNull<S, T> {
    override fun create(desc: Boolean, nullsFirst: Boolean, nullsLast: Boolean): NativeScalarBase<S, T> =
        NativeScalarSized(prop, desc, nullsFirst, nullsLast, true)
}

private open class NativeScalarSized<S, T>(
    prop: ImmutableProp,
    desc: Boolean,
    nullsFirst: Boolean,
    nullsLast: Boolean,
    private val nonNullFlag: Boolean
) : NativeScalarBase<S, T>(prop, desc, nullsFirst, nullsLast) {
    override fun create(desc: Boolean, nullsFirst: Boolean, nullsLast: Boolean): NativeScalarBase<S, T> =
        NativeScalarSized(prop, desc, nullsFirst, nullsLast, nonNullFlag)
}

private open class NativeScalarNullable<S, T>(prop: ImmutableProp) :
    NativeScalarBase<S, T>(nullable(prop)), TypedProp.Scalar.Nullable<S, T> {
    override fun create(desc: Boolean, nullsFirst: Boolean, nullsLast: Boolean): NativeScalarBase<S, T> =
        NativeScalarNullable(prop)
}

private class NativeStringScalarNonNull<S>(prop: ImmutableProp) :
    NativeScalarBase<S, String>(requireString(prop)), TypedProp.StringScalar.NonNull<S>

private class NativeStringScalarNullable<S>(prop: ImmutableProp) :
    NativeScalarBase<S, String>(requireString(prop)), TypedProp.StringScalar.Nullable<S>

private class NativeNumericScalarNonNull<S, N>(prop: ImmutableProp) :
    NativeScalarBase<S, N>(requireNumber(prop)), TypedProp.NumricScalar.NonNull<S, N>
    where N : Number, N : Comparable<N>

private class NativeNumericScalarNullable<S, N>(prop: ImmutableProp) :
    NativeScalarBase<S, N>(requireNumber(prop)), TypedProp.NumricScalar.Nullable<S, N>
    where N : Number, N : Comparable<N>

private class NativeComparableScalarNonNull<S, T>(prop: ImmutableProp) :
    NativeScalarBase<S, T>(requireComparable(prop)), TypedProp.ComparableScalar.NonNull<S, T>
    where T : Comparable<*>

private class NativeComparableScalarNullable<S, T>(prop: ImmutableProp) :
    NativeScalarBase<S, T>(requireComparable(prop)), TypedProp.ComparableScalar.Nullable<S, T>
    where T : Comparable<*>

private open class NativeScalarListBase<S, T>(
    prop: ImmutableProp
) : NativeTypedPropBase<S, T>(prop), TypedProp.ScalarList<S, T> {
    init {
        if (prop.category != ImmutablePropCategory.SCALAR_LIST) {
            throw IllegalArgumentException("\"$prop\" is not scalar list property")
        }
    }
}

private class NativeScalarListNonNull<S, T>(prop: ImmutableProp) :
    NativeScalarListBase<S, T>(nonNull(prop)), TypedProp.ScalarList.NonNull<S, T>

private class NativeScalarListNullable<S, T>(prop: ImmutableProp) :
    NativeScalarListBase<S, T>(nullable(prop)), TypedProp.ScalarList.Nullable<S, T>

private open class NativeReferenceBase<S, T>(
    prop: ImmutableProp
) : NativeTypedPropBase<S, T>(prop), TypedProp.Reference<S, T> {
    init {
        if (prop.category != ImmutablePropCategory.REFERENCE) {
            throw IllegalArgumentException("\"$prop\" is not reference property")
        }
    }
}

private class NativeReferenceNonNull<S, T>(prop: ImmutableProp) :
    NativeReferenceBase<S, T>(nonNull(prop)), TypedProp.Reference.NonNull<S, T>

private class NativeReferenceNullable<S, T>(prop: ImmutableProp) :
    NativeReferenceBase<S, T>(nullable(prop)), TypedProp.Reference.Nullable<S, T>

private class NativeReferenceList<S, T>(prop: ImmutableProp) :
    NativeTypedPropBase<S, T>(prop), TypedProp.ReferenceList<S, T> {
    init {
        if (prop.category != ImmutablePropCategory.REFERENCE_LIST) {
            throw IllegalArgumentException("\"$prop\" is not reference list property")
        }
    }
}

private fun nonNull(prop: ImmutableProp): ImmutableProp {
    if (prop.isNullable) throw IllegalArgumentException("Cannot create non-null prop because \"$prop\" is nullable")
    return prop
}

private fun nullable(prop: ImmutableProp): ImmutableProp {
    if (!prop.isNullable) throw IllegalArgumentException("Cannot create nullable prop because \"$prop\" is not nullable")
    return prop
}

private fun requireScalar(prop: ImmutableProp): ImmutableProp {
    if (prop.category != ImmutablePropCategory.SCALAR) {
        throw IllegalArgumentException("\"$prop\" is not scalar property")
    }
    return prop
}

private fun requireString(prop: ImmutableProp): ImmutableProp {
    requireScalar(prop)
    if (prop.elementClass.simpleName != "String") {
        throw IllegalArgumentException("Cannot create string scalar because \"$prop\" does not return string")
    }
    return prop
}

private val NUMBER_NAMES = setOf("Byte", "Short", "Int", "Long", "Float", "Double", "Number")

private fun requireNumber(prop: ImmutableProp): ImmutableProp {
    requireScalar(prop)
    if (prop.elementClass.simpleName !in NUMBER_NAMES) {
        throw IllegalArgumentException("Cannot create numeric scalar because \"$prop\" does not return numeric")
    }
    return prop
}

private fun requireComparable(prop: ImmutableProp): ImmutableProp {
    requireScalar(prop)
    return prop
}

internal object NativeTypedPropImpl {

    @Suppress("UNCHECKED_CAST")
    fun <S, T> scalar(prop: ImmutableProp): TypedProp.Scalar<S, T> {
        requireScalar(prop)
        return if (prop.isNullable) {
            NativeScalarNullable<S, T>(prop)
        } else {
            NativeScalarNonNull<S, T>(prop)
        }
    }

    @Suppress("UNCHECKED_CAST")
    fun <S, T> scalarList(prop: ImmutableProp): TypedProp.ScalarList<S, T> =
        if (prop.isNullable) NativeScalarListNullable(prop) else NativeScalarListNonNull(prop)

    @Suppress("UNCHECKED_CAST")
    fun <S, T> reference(prop: ImmutableProp): TypedProp.Reference<S, T> =
        if (prop.isNullable) NativeReferenceNullable(prop) else NativeReferenceNonNull(prop)

    @Suppress("UNCHECKED_CAST")
    fun <S, T> referenceList(prop: ImmutableProp): TypedProp.ReferenceList<S, T> =
        NativeReferenceList(prop)

    @Suppress("UNCHECKED_CAST")
    fun <S> nonNullString(prop: ImmutableProp): TypedProp.StringScalar.NonNull<S> =
        NativeStringScalarNonNull(requireString(nonNull(prop)))

    @Suppress("UNCHECKED_CAST")
    fun <S> nullableString(prop: ImmutableProp): TypedProp.StringScalar.Nullable<S> =
        NativeStringScalarNullable(requireString(nullable(prop)))

    @Suppress("UNCHECKED_CAST")
    fun <S, N> nonNullNumber(prop: ImmutableProp): TypedProp.NumricScalar.NonNull<S, N>
        where N : Number, N : Comparable<N> = NativeNumericScalarNonNull(requireNumber(nonNull(prop)))

    @Suppress("UNCHECKED_CAST")
    fun <S, N> nullableNumber(prop: ImmutableProp): TypedProp.NumricScalar.Nullable<S, N>
        where N : Number, N : Comparable<N> = NativeNumericScalarNullable(requireNumber(nullable(prop)))

    @Suppress("UNCHECKED_CAST")
    fun <S, T> nonNullComparable(prop: ImmutableProp): TypedProp.ComparableScalar.NonNull<S, T>
        where T : Comparable<*> = NativeComparableScalarNonNull(requireComparable(nonNull(prop)))

    @Suppress("UNCHECKED_CAST")
    fun <S, T> nullableComparable(prop: ImmutableProp): TypedProp.ComparableScalar.Nullable<S, T>
        where T : Comparable<*> = NativeComparableScalarNullable(requireComparable(nullable(prop)))

    @Suppress("UNCHECKED_CAST")
    fun <S, T> nonNullScalar(prop: ImmutableProp): TypedProp.Scalar.NonNull<S, T> =
        NativeScalarNonNull(requireScalar(nonNull(prop)))

    @Suppress("UNCHECKED_CAST")
    fun <S, T> nullableScalar(prop: ImmutableProp): TypedProp.Scalar.Nullable<S, T> =
        NativeScalarNullable(requireScalar(nullable(prop)))

    @Suppress("UNCHECKED_CAST")
    fun <S, T> nonNullScalarList(prop: ImmutableProp): TypedProp.ScalarList.NonNull<S, T> =
        NativeScalarListNonNull(nonNull(prop))

    @Suppress("UNCHECKED_CAST")
    fun <S, T> nullableScalarList(prop: ImmutableProp): TypedProp.ScalarList.Nullable<S, T> =
        NativeScalarListNullable(nullable(prop))

    @Suppress("UNCHECKED_CAST")
    fun <S, T> nonNullReference(prop: ImmutableProp): TypedProp.Reference.NonNull<S, T> =
        NativeReferenceNonNull(nonNull(prop))

    @Suppress("UNCHECKED_CAST")
    fun <S, T> nullableReference(prop: ImmutableProp): TypedProp.Reference.Nullable<S, T> =
        NativeReferenceNullable(nullable(prop))
}
