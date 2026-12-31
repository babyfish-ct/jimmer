package org.babyfish.jimmer.meta

import org.babyfish.jimmer.meta.impl.TypedPropImpl

/*
 * TypedProp<S, T> does not delete the wrapped ImmutableProp,
 * because the raw behavior of hashCode/equals of ImmutableProp is very important.
 */
interface TypedProp<S, T> {

    fun unwrap(): ImmutableProp

    fun match(prop: ImmutableProp): Boolean = prop === unwrap()

    fun isLoaded(immutable: Any?): Boolean

    interface NonNull<S, T> : TypedProp<S, T>

    interface Nullable<S, T> : TypedProp<S, T>

    interface Single<S, T> : TypedProp<S, T>

    interface Multiple<S, T> : TypedProp<S, T>

    interface Scalar<S, T> : TypedProp<S, T>, Single<S, T> {
        fun asc(): Scalar<S, T>
        fun desc(): Scalar<S, T>
        fun nullsFirst(): Scalar<S, T>
        fun nullsLast(): Scalar<S, T>
        val isDesc: Boolean
        val isNullsFirst: Boolean
        val isNullsLast: Boolean
        interface NonNull<S, T> : Scalar<S, T>, TypedProp.NonNull<S, T>
        interface Nullable<S, T> : Scalar<S, T>, TypedProp.Nullable<S, T>
    }

    interface StringScalar<S> : Scalar<S, String> {
        interface NonNull<S> : StringScalar<S>, Scalar.NonNull<S, String>
        interface Nullable<S> : StringScalar<S>, Scalar.Nullable<S, String>
    }

    interface NumricScalar<S, N> : Scalar<S, N> where N : Number, N : Comparable<N> {
        interface NonNull<S, N> : NumricScalar<S, N>, Scalar.NonNull<S, N>
            where N : Number, N : Comparable<N>

        interface Nullable<S, N> : NumricScalar<S, N>, Scalar.Nullable<S, N>
            where N : Number, N : Comparable<N>
    }

    interface ComparableScalar<S, T> : Scalar<S, T> where T : Comparable<*> {
        interface NonNull<S, T> : ComparableScalar<S, T>, Scalar.NonNull<S, T>
            where T : Comparable<*>

        interface Nullable<S, T> : ComparableScalar<S, T>, Scalar.Nullable<S, T>
            where T : Comparable<*>
    }

    interface ScalarList<S, T> : TypedProp<S, T>, Multiple<S, T> {
        interface NonNull<S, T> : ScalarList<S, T>, TypedProp.NonNull<S, T>
        interface Nullable<S, T> : ScalarList<S, T>, TypedProp.Nullable<S, T>
    }

    interface Association<S, T> : TypedProp<S, T>

    interface Reference<S, T> : Association<S, T>, Single<S, T> {
        interface NonNull<S, T> : Reference<S, T>, TypedProp.NonNull<S, T>
        interface Nullable<S, T> : Reference<S, T>, TypedProp.Nullable<S, T>
    }

    interface ReferenceList<S, T> : Association<S, T>, Multiple<S, T>, TypedProp.NonNull<S, T>

    companion object {

        @JvmStatic
        fun <S, T> scalar(prop: ImmutableProp): Scalar<S, T> =
            TypedPropImpl.Scalar.of(prop)

        @JvmStatic
        fun <S, T> scalarList(prop: ImmutableProp): ScalarList<S, T> =
            TypedPropImpl.ScalarList.of(prop)

        @JvmStatic
        fun <S, T> reference(prop: ImmutableProp): Reference<S, T> =
            TypedPropImpl.Reference.of(prop)

        @JvmStatic
        fun <S, T> referenceList(prop: ImmutableProp): ReferenceList<S, T> =
            TypedPropImpl.ReferenceList(prop)

        @JvmStatic
        fun <S> nonNullString(prop: ImmutableProp): StringScalar.NonNull<S> =
            TypedPropImpl.StringScalar.NonNull(prop)

        @JvmStatic
        fun <S> nullableString(prop: ImmutableProp): StringScalar.Nullable<S> =
            TypedPropImpl.StringScalar.Nullable(prop)

        @JvmStatic
        fun <S, N> nonNullNumber(prop: ImmutableProp): NumricScalar.NonNull<S, N>
            where N : Number, N : Comparable<N> =
            TypedPropImpl.NumericScalar.NonNull(prop)

        @JvmStatic
        fun <S, N> nullableNumber(prop: ImmutableProp): NumricScalar.Nullable<S, N>
            where N : Number, N : Comparable<N> =
            TypedPropImpl.NumericScalar.Nullable(prop)

        @JvmStatic
        fun <S, T> nonNullComparable(prop: ImmutableProp): ComparableScalar.NonNull<S, T>
            where T : Comparable<*> =
            TypedPropImpl.ComparableScalar.NonNull(prop)

        @JvmStatic
        fun <S, T> nullableComparable(prop: ImmutableProp): ComparableScalar.Nullable<S, T>
            where T : Comparable<*> =
            TypedPropImpl.ComparableScalar.Nullable(prop)

        @JvmStatic
        fun <S, T> nonNullScalar(prop: ImmutableProp): Scalar.NonNull<S, T> =
            TypedPropImpl.Scalar.NonNull(prop)

        @JvmStatic
        fun <S, T> nullableScalar(prop: ImmutableProp): Scalar.Nullable<S, T> =
            TypedPropImpl.Scalar.Nullable(prop)

        @JvmStatic
        fun <S, T> nonNullScalarList(prop: ImmutableProp): ScalarList.NonNull<S, T> =
            TypedPropImpl.ScalarList.NonNull(prop)

        @JvmStatic
        fun <S, T> nullableScalarList(prop: ImmutableProp): ScalarList.Nullable<S, T> =
            TypedPropImpl.ScalarList.Nullable(prop)

        @JvmStatic
        fun <S, T> nonNullReference(prop: ImmutableProp): Reference.NonNull<S, T> =
            TypedPropImpl.Reference.NonNull(prop)

        @JvmStatic
        fun <S, T> nullableReference(prop: ImmutableProp): Reference.Nullable<S, T> =
            TypedPropImpl.Reference.Nullable(prop)
    }
}
