package org.babyfish.jimmer.sql.ast.impl.mutation

import kotlin.jvm.JvmStatic

import org.babyfish.jimmer.meta.ImmutableProp
import org.babyfish.jimmer.runtime.ImmutableSpi
import org.babyfish.jimmer.sql.ast.tuple.Tuple2
import org.babyfish.jimmer.sql.compat.PlatformPredicate

interface IdPairs {

    fun tuples(): Collection<Tuple2<Any?, Any?>>

    fun entries(): Collection<Tuple2<Any?, Collection<Any?>>>

    fun isEmpty(): Boolean

    interface Retain : IdPairs

    companion object {

        @JvmStatic
        fun retain(rows: Collection<ImmutableSpi>, prop: ImmutableProp): Retain =
            EntityIdPairsImpl(rows, prop)

        @JvmStatic
        fun retain(
            rows: Collection<ImmutableSpi>,
            prop: ImmutableProp,
            targetFilter: PlatformPredicate<ImmutableSpi>
        ): Retain =
            EntityIdPairsImpl(rows, prop, targetFilter)

        @JvmStatic
        fun retain(idPairs: IdPairs): Retain {
            if (idPairs is Retain) {
                return idPairs
            }
            return object : Retain {
                override fun tuples(): Collection<Tuple2<Any?, Any?>> =
                    idPairs.tuples()

                override fun entries(): Collection<Tuple2<Any?, Collection<Any?>>> =
                    idPairs.entries()

                override fun isEmpty(): Boolean =
                    idPairs.isEmpty()
            }
        }

        @JvmStatic
        fun of(tuples: Collection<Tuple2<Any?, Any?>>): IdPairs =
            TupleIdPairsImpl(tuples)

        @JvmStatic
        fun of(vararg tuples: Tuple2<Any?, Any?>): IdPairs =
            TupleIdPairsImpl(tuples.toList())
    }
}
