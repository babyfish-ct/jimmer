package org.babyfish.jimmer.meta

import org.babyfish.jimmer.meta.impl.TypedPropImpl

/*
 * TypedProp<S, T> does not delete the wrapped ImmutableProp,
 * because the raw behavior of hashCode/equals of ImmutableProp is very important.
 */
actual interface TypedProp<S, T> {

    actual fun unwrap(): ImmutableProp

    fun match(prop: ImmutableProp): Boolean = prop === unwrap()

    actual fun isLoaded(immutable: Any?): Boolean

    actual interface NonNull<S, T> : TypedProp<S, T>

    actual interface Nullable<S, T> : TypedProp<S, T>

    actual interface Single<S, T> : TypedProp<S, T>

    actual interface Multiple<S, T> : TypedProp<S, T>

    actual interface Scalar<S, T> : TypedProp<S, T>, Single<S, T> {
        actual fun asc(): Scalar<S, T>
        actual fun desc(): Scalar<S, T>
        actual fun nullsFirst(): Scalar<S, T>
        actual fun nullsLast(): Scalar<S, T>
        actual val isDesc: Boolean
        actual val isNullsFirst: Boolean
        actual val isNullsLast: Boolean
        actual interface NonNull<S, T> : Scalar<S, T>, TypedProp.NonNull<S, T>
        actual interface Nullable<S, T> : Scalar<S, T>, TypedProp.Nullable<S, T>
    }

    actual interface StringScalar<S> : Scalar<S, String> {
        actual interface NonNull<S> : StringScalar<S>, Scalar.NonNull<S, String>
        actual interface Nullable<S> : StringScalar<S>, Scalar.Nullable<S, String>
    }

    actual interface NumricScalar<S, N> : Scalar<S, N> where N : Number, N : Comparable<N> {
        actual interface NonNull<S, N> : NumricScalar<S, N>, Scalar.NonNull<S, N>
            where N : Number, N : Comparable<N>

        actual interface Nullable<S, N> : NumricScalar<S, N>, Scalar.Nullable<S, N>
            where N : Number, N : Comparable<N>
    }

    actual interface ComparableScalar<S, T> : Scalar<S, T> where T : Comparable<*> {
        actual interface NonNull<S, T> : ComparableScalar<S, T>, Scalar.NonNull<S, T>
            where T : Comparable<*>

        actual interface Nullable<S, T> : ComparableScalar<S, T>, Scalar.Nullable<S, T>
            where T : Comparable<*>
    }

    actual interface ScalarList<S, T> : TypedProp<S, T>, Multiple<S, T> {
        actual interface NonNull<S, T> : ScalarList<S, T>, TypedProp.NonNull<S, T>
        actual interface Nullable<S, T> : ScalarList<S, T>, TypedProp.Nullable<S, T>
    }

    actual interface Association<S, T> : TypedProp<S, T>

    actual interface Reference<S, T> : Association<S, T>, Single<S, T> {
        actual interface NonNull<S, T> : Reference<S, T>, TypedProp.NonNull<S, T>
        actual interface Nullable<S, T> : Reference<S, T>, TypedProp.Nullable<S, T>
    }

    actual interface ReferenceList<S, T> : Association<S, T>, Multiple<S, T>, TypedProp.NonNull<S, T>

    actual companion object {

        @JvmStatic
        actual fun <S, T> scalar(prop: ImmutableProp): Scalar<S, T> =
            TypedPropImpl.Scalar.of(prop)

        @JvmStatic
        actual fun <S, T> scalarList(prop: ImmutableProp): ScalarList<S, T> =
            TypedPropImpl.ScalarList.of(prop)

        @JvmStatic
        actual fun <S, T> reference(prop: ImmutableProp): Reference<S, T> =
            TypedPropImpl.Reference.of(prop)

        @JvmStatic
        actual fun <S, T> referenceList(prop: ImmutableProp): ReferenceList<S, T> =
            TypedPropImpl.ReferenceList(prop)

        @JvmStatic
        actual fun <S> nonNullString(prop: ImmutableProp): StringScalar.NonNull<S> =
            TypedPropImpl.StringScalar.NonNull(prop)

        @JvmStatic
        actual fun <S> nullableString(prop: ImmutableProp): StringScalar.Nullable<S> =
            TypedPropImpl.StringScalar.Nullable(prop)

        @JvmStatic
        actual fun <S, N> nonNullNumber(prop: ImmutableProp): NumricScalar.NonNull<S, N>
            where N : Number, N : Comparable<N> =
            TypedPropImpl.NumericScalar.NonNull(prop)

        @JvmStatic
        actual fun <S, N> nullableNumber(prop: ImmutableProp): NumricScalar.Nullable<S, N>
            where N : Number, N : Comparable<N> =
            TypedPropImpl.NumericScalar.Nullable(prop)

        @JvmStatic
        actual fun <S, T> nonNullComparable(prop: ImmutableProp): ComparableScalar.NonNull<S, T>
            where T : Comparable<*> =
            TypedPropImpl.ComparableScalar.NonNull(prop)

        @JvmStatic
        actual fun <S, T> nullableComparable(prop: ImmutableProp): ComparableScalar.Nullable<S, T>
            where T : Comparable<*> =
            TypedPropImpl.ComparableScalar.Nullable(prop)

        @JvmStatic
        actual fun <S, T> nonNullScalar(prop: ImmutableProp): Scalar.NonNull<S, T> =
            TypedPropImpl.Scalar.NonNull(prop)

        @JvmStatic
        actual fun <S, T> nullableScalar(prop: ImmutableProp): Scalar.Nullable<S, T> =
            TypedPropImpl.Scalar.Nullable(prop)

        @JvmStatic
        actual fun <S, T> nonNullScalarList(prop: ImmutableProp): ScalarList.NonNull<S, T> =
            TypedPropImpl.ScalarList.NonNull(prop)

        @JvmStatic
        actual fun <S, T> nullableScalarList(prop: ImmutableProp): ScalarList.Nullable<S, T> =
            TypedPropImpl.ScalarList.Nullable(prop)

        @JvmStatic
        actual fun <S, T> nonNullReference(prop: ImmutableProp): Reference.NonNull<S, T> =
            TypedPropImpl.Reference.NonNull(prop)

        @JvmStatic
        actual fun <S, T> nullableReference(prop: ImmutableProp): Reference.Nullable<S, T> =
            TypedPropImpl.Reference.Nullable(prop)
    }
}
