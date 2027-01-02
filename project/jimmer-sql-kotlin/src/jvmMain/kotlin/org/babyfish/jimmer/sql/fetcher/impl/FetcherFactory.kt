package org.babyfish.jimmer.sql.fetcher.impl

import org.babyfish.jimmer.meta.ImmutableProp
import org.babyfish.jimmer.meta.ImmutableType
import org.babyfish.jimmer.sql.fetcher.Fetcher
import java.util.Collections
import java.util.LinkedList
import java.util.function.BiPredicate

class FetcherFactory private constructor() {

    fun interface PropFilter {

        fun test(
            type: ImmutableType,
            prop: ImmutableProp,
            path: List<@JvmSuppressWildcards ImmutableProp>
        ): Boolean
    }

    companion object {

        @JvmStatic
        fun <E> filter(
            self: Fetcher<E>,
            typePredicate: BiPredicate<ImmutableType, List<@JvmSuppressWildcards ImmutableProp>>?,
            propPredicate: BiPredicate<ImmutableProp, List<@JvmSuppressWildcards ImmutableProp>>?
        ): Fetcher<E> {
            if (typePredicate == null && propPredicate == null) {
                return self
            }
            return filterImpl(
                self as FetcherImpl<E>,
                typePredicate,
                if (propPredicate != null) {
                    PropFilter { type, prop, path -> propPredicate.test(prop, path) }
                } else {
                    null
                },
                LinkedList()
            )!!
        }

        @JvmStatic
        fun <E> filterByTypedProp(
            self: Fetcher<E>,
            typePredicate: BiPredicate<ImmutableType, List<@JvmSuppressWildcards ImmutableProp>>?,
            propPredicate: PropFilter?
        ): Fetcher<E> {
            if (typePredicate == null && propPredicate == null) {
                return self
            }
            return filterImpl(
                self as FetcherImpl<E>,
                typePredicate,
                propPredicate,
                LinkedList()
            )!!
        }

        private fun <E> filterImpl(
            self: FetcherImpl<E>?,
            typePredicate: BiPredicate<ImmutableType, List<@JvmSuppressWildcards ImmutableProp>>?,
            propPredicate: PropFilter?,
            path: LinkedList<ImmutableProp>
        ): FetcherImpl<E>? {
            if (self == null) {
                return null
            }
            if (typePredicate != null &&
                !typePredicate.test(self.immutableType, Collections.unmodifiableList(path))
            ) {
                return null
            }
            val filteredPrevFetcher = filterImpl(self.prev, typePredicate, propPredicate, path)
            val branchFetcher = self.typeBranchFetcher
            if (branchFetcher != null) {
                val filteredTypeBranchFetcher = filterImpl(
                    branchFetcher as FetcherImpl<E>,
                    typePredicate,
                    propPredicate,
                    path
                )
                return if (filteredTypeBranchFetcher != null) {
                    FetcherImpl(filteredPrevFetcher, filteredTypeBranchFetcher)
                } else {
                    filteredPrevFetcher
                }
            }
            val selfProp = self.prop
            if (!self.negative && selfProp != null && !selfProp.isId) {
                if (propPredicate != null && !propPredicate.test(
                        self.immutableType,
                        selfProp,
                        Collections.unmodifiableList(path)
                    )
                ) {
                    return filteredPrevFetcher
                }
                val childFetcher = self.childFetcher
                if (childFetcher != null) {
                    path.addLast(selfProp)
                    val filteredChildFetcher = filterImpl(
                        childFetcher as FetcherImpl<E>,
                        typePredicate,
                        propPredicate,
                        path
                    )
                    path.pollLast()
                    if (filteredChildFetcher == null) {
                        return filteredPrevFetcher
                    }
                    return FetcherImpl(filteredPrevFetcher, self, filteredChildFetcher)
                }
            }
            return FetcherImpl(filteredPrevFetcher, self, self.childFetcher)
        }

        @JvmStatic
        fun <E> excludeMicroServiceNameExceptRoot(
            fetcher: Fetcher<E>,
            microServiceName: String?
        ): Fetcher<E> =
            filter(
                fetcher,
                { type, path -> path.isEmpty() || !type.microServiceName.equals(microServiceName) },
                null
            )
    }
}
