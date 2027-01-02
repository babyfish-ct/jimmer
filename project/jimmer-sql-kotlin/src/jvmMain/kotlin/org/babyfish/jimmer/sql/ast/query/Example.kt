package org.babyfish.jimmer.sql.ast.query

import org.babyfish.jimmer.View
import org.babyfish.jimmer.lang.NewChain
import org.babyfish.jimmer.meta.TypedProp
import org.babyfish.jimmer.sql.ast.LikeMode
import org.babyfish.jimmer.sql.ast.impl.ExampleImpl

interface Example<E> {

    @NewChain
    fun match(mode: MatchMode): Example<E>

    @NewChain
    fun match(prop: TypedProp<E, *>, matchMode: MatchMode): Example<E>

    @NewChain
    fun trim(): Example<E>

    @NewChain
    fun trim(prop: TypedProp.Scalar<E, String>): Example<E>

    @NewChain
    fun like(prop: TypedProp.Scalar<E, String>): Example<E> =
        like(prop, LikeMode.ANYWHERE)

    @NewChain
    fun like(prop: TypedProp.Scalar<E, String>, likeMode: LikeMode): Example<E>

    @NewChain
    fun ilike(prop: TypedProp.Scalar<E, String>): Example<E> =
        ilike(prop, LikeMode.ANYWHERE)

    @NewChain
    fun ilike(prop: TypedProp.Scalar<E, String>, likeMode: LikeMode): Example<E>

    @NewChain
    fun ignoreZero(prop: TypedProp.Scalar<E, out Number>): Example<E>

    enum class MatchMode {
        NOT_EMPTY,
        NOT_NULL,
        NULLABLE
    }

    companion object {

        @JvmStatic
        fun <E> of(obj: E): Example<E> {
            if (obj is View<*>) {
                throw IllegalArgumentException(
                    "entity cannot be view, " +
                        "please call another overloaded function whose parameter is view"
                )
            }
            return ExampleImpl(obj)
        }

        @JvmStatic
        fun <E> of(view: View<E>): Example<E> =
            ExampleImpl(view.toEntity())
    }
}
