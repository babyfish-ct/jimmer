package org.babyfish.jimmer.meta.impl

import org.babyfish.jimmer.meta.*
import org.babyfish.jimmer.runtime.ImmutableSpi

open class TypedPropImpl<S, T> protected constructor(
    @JvmField protected val prop: ImmutableProp
) : TypedProp<S, T> {

    init {
        if (prop is TypedProp<*, *>) {
            throw IllegalArgumentException("TypedProp can only wrap raw prop")
        }
    }

    override fun toString(): String = prop.toString()

    override fun unwrap(): ImmutableProp = prop

    override fun isLoaded(immutable: Any?): Boolean =
        immutable == null || (immutable as ImmutableSpi).__isLoaded(prop.id)

    open class Scalar<S, T> : TypedPropImpl<S, T>, TypedProp.Scalar<S, T> {

        private val desc: Boolean

        private val nullsFirst: Boolean

        private val nullsLast: Boolean

        constructor(prop: ImmutableProp) : this(prop, false, false, false)

        protected constructor(
            prop: ImmutableProp,
            desc: Boolean,
            nullsFirst: Boolean,
            nullsLast: Boolean
        ) : super(prop) {
            this.desc = desc
            this.nullsFirst = nullsFirst
            this.nullsLast = nullsLast
            if (!prop.isScalar(TargetLevel.OBJECT)) {
                throw IllegalArgumentException(
                    "\"" +
                        prop +
                        "\" is not scalar property"
                )
            }
        }

        override fun asc(): TypedProp.Scalar<S, T> {
            if (!desc) {
                return this
            }
            return Scalar<S, T>(prop, false, nullsFirst, nullsLast)
        }

        override fun desc(): TypedProp.Scalar<S, T> {
            if (desc) {
                return this
            }
            return Scalar<S, T>(prop, true, nullsFirst, nullsLast)
        }

        override fun nullsFirst(): TypedProp.Scalar<S, T> {
            if (nullsFirst) {
                return this
            }
            return Scalar<S, T>(prop, desc, true, false)
        }

        override fun nullsLast(): TypedProp.Scalar<S, T> {
            if (nullsLast) {
                return this
            }
            return Scalar<S, T>(prop, desc, false, true)
        }

        override val isDesc: Boolean
            get() = desc

        override val isNullsFirst: Boolean
            get() = nullsFirst

        override val isNullsLast: Boolean
            get() = nullsLast

        override fun toString(): String {
            val builder = StringBuilder(super.toString())
            if (desc) {
                builder.append(" desc")
            }
            if (nullsFirst) {
                builder.append(" nullsFirst")
            }
            if (nullsLast) {
                builder.append(" nullLast")
            }
            return builder.toString()
        }

        open class NonNull<S, T>(prop: ImmutableProp) :
            Scalar<S, T>(nonNull(prop)), TypedProp.Scalar.NonNull<S, T>

        open class Nullable<S, T>(prop: ImmutableProp) :
            Scalar<S, T>(nullable(prop)), TypedProp.Scalar.Nullable<S, T>

        companion object {

            @JvmStatic
            @Suppress("UNCHECKED_CAST")
            fun <S, T> of(prop: ImmutableProp): TypedProp.Scalar<S, T> {
                val type = prop.returnClass
                val nullable = prop.isNullable
                if (type == String::class.java) {
                    return if (nullable) {
                        StringScalar.Nullable<S>(prop) as TypedProp.Scalar<S, T>
                    } else {
                        StringScalar.NonNull<S>(prop) as TypedProp.Scalar<S, T>
                    }
                }
                if (Number::class.java.isAssignableFrom(type)) {
                    return if (nullable) {
                        NumericScalar.Nullable<S, Int>(prop) as TypedProp.Scalar<S, T>
                    } else {
                        NumericScalar.NonNull<S, Int>(prop) as TypedProp.Scalar<S, T>
                    }
                }
                if (Comparable::class.java.isAssignableFrom(type)) {
                    return if (nullable) {
                        ComparableScalar.Nullable<S, String>(prop) as TypedProp.Scalar<S, T>
                    } else {
                        ComparableScalar.NonNull<S, String>(prop) as TypedProp.Scalar<S, T>
                    }
                }
                return if (nullable) {
                    Scalar.Nullable<S, Any?>(prop) as TypedProp.Scalar<S, T>
                } else {
                    Scalar.NonNull<S, Any?>(prop) as TypedProp.Scalar<S, T>
                }
            }
        }
    }

    abstract class StringScalar<S> : Scalar<S, String>, TypedProp.StringScalar<S> {

        protected constructor(prop: ImmutableProp) : super(prop) {
            if (prop.returnClass != String::class.java) {
                throw IllegalArgumentException(
                    "Cannot create string scalar because \"" +
                        prop +
                        "\" does not return string"
                )
            }
        }

        open class NonNull<S>(prop: ImmutableProp) :
            StringScalar<S>(nonNull(prop)), TypedProp.StringScalar.NonNull<S>

        open class Nullable<S>(prop: ImmutableProp) :
            StringScalar<S>(nullable(prop)), TypedProp.StringScalar.Nullable<S>
    }

    abstract class NumericScalar<S, N> : Scalar<S, N>, TypedProp.NumricScalar<S, N>
        where N : Number, N : Comparable<N> {

        protected constructor(prop: ImmutableProp) : super(prop) {
            if (!Number::class.java.isAssignableFrom(prop.returnClass)) {
                throw IllegalArgumentException(
                    "Cannot create numeric scalar because \"" +
                        prop +
                        "\" does not return numeric"
                )
            }
        }

        open class NonNull<S, N>(prop: ImmutableProp) :
            NumericScalar<S, N>(nonNull(prop)), TypedProp.NumricScalar.NonNull<S, N>
            where N : Number, N : Comparable<N>

        open class Nullable<S, N>(prop: ImmutableProp) :
            NumericScalar<S, N>(nullable(prop)), TypedProp.NumricScalar.Nullable<S, N>
            where N : Number, N : Comparable<N>
    }

    abstract class ComparableScalar<S, T> : Scalar<S, T>, TypedProp.ComparableScalar<S, T>
        where T : Comparable<*> {

        protected constructor(prop: ImmutableProp) : super(prop) {
            if (!Comparable::class.java.isAssignableFrom(prop.returnClass)) {
                throw IllegalArgumentException(
                    "Cannot create comparable scalar because \"" +
                        prop +
                        "\" does not return comparable"
                )
            }
        }

        open class NonNull<S, T>(prop: ImmutableProp) :
            ComparableScalar<S, T>(nonNull(prop)), TypedProp.ComparableScalar.NonNull<S, T>
            where T : Comparable<*>

        open class Nullable<S, T>(prop: ImmutableProp) :
            ComparableScalar<S, T>(nullable(prop)), TypedProp.ComparableScalar.Nullable<S, T>
            where T : Comparable<*>
    }

    abstract class ScalarList<S, T> : TypedPropImpl<S, T>, TypedProp.ScalarList<S, T> {

        protected constructor(prop: ImmutableProp) : super(prop) {
            if (!prop.isScalarList) {
                throw IllegalArgumentException(
                    "\"" +
                        prop +
                        "\" is not scalar list property"
                )
            }
        }

        open class NonNull<S, T>(prop: ImmutableProp) :
            ScalarList<S, T>(nonNull(prop)), TypedProp.ScalarList.NonNull<S, T>

        open class Nullable<S, T>(prop: ImmutableProp) :
            ScalarList<S, T>(nullable(prop)), TypedProp.ScalarList.Nullable<S, T>

        companion object {

            @JvmStatic
            fun <S, T> of(prop: ImmutableProp): TypedProp.ScalarList<S, T> =
                if (prop.isNullable) {
                    Nullable<S, T>(prop)
                } else {
                    NonNull<S, T>(prop)
                }
        }
    }

    abstract class Reference<S, T> : TypedPropImpl<S, T>, TypedProp.Reference<S, T> {

        protected constructor(prop: ImmutableProp) : super(prop) {
            if (!prop.isReference(TargetLevel.OBJECT)) {
                throw IllegalArgumentException(
                    "\"" +
                        prop +
                        "\" is not reference property"
                )
            }
        }

        open class NonNull<S, T>(prop: ImmutableProp) :
            Reference<S, T>(nonNull(prop)), TypedProp.Reference.NonNull<S, T>

        open class Nullable<S, T>(prop: ImmutableProp) :
            Reference<S, T>(nullable(prop)), TypedProp.Reference.Nullable<S, T>

        companion object {

            @JvmStatic
            fun <S, T> of(prop: ImmutableProp): TypedProp.Reference<S, T> =
                if (prop.isNullable) {
                    Nullable<S, T>(prop)
                } else {
                    NonNull<S, T>(prop)
                }
        }
    }

    open class ReferenceList<S, T>(prop: ImmutableProp) :
        TypedPropImpl<S, T>(prop), TypedProp.ReferenceList<S, T> {

        init {
            if (!prop.isReferenceList(TargetLevel.OBJECT)) {
                throw IllegalArgumentException(
                    "\"" +
                        prop +
                        "\" is not reference list property"
                )
            }
        }
    }
}

private fun nonNull(prop: ImmutableProp): ImmutableProp {
    if (prop.isNullable) {
        throw IllegalArgumentException(
            "Cannot create non-null prop because \"" +
                prop +
                "\" is nullable"
        )
    }
    return prop
}

private fun nullable(prop: ImmutableProp): ImmutableProp {
    if (!prop.isNullable) {
        throw IllegalArgumentException(
            "Cannot create nullable prop because \"" +
                prop +
                "\" is not nullable"
        )
    }
    return prop
}
