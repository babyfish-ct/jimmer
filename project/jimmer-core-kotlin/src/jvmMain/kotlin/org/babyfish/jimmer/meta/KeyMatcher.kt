package org.babyfish.jimmer.meta

import org.babyfish.jimmer.meta.impl.KeyMatcherImpl
import java.util.Collections

interface KeyMatcher {

    fun toMap(): Map<String, Set<ImmutableProp>>

    val allProps: List<ImmutableProp>

    fun match(entity: Any?): Group?

    fun match(props: Iterable<@JvmSuppressWildcards ImmutableProp>): Group?

    fun matchedKeyProps(entity: Any?): Set<ImmutableProp> {
        val group = match(entity) ?: return Collections.emptySet<ImmutableProp>()
        return group.props
    }

    fun getGroup(name: String): Group? {
        val props = toMap()[name] ?: return null
        return Group(name, props)
    }

    fun missedProps(props: Iterable<@JvmSuppressWildcards ImmutableProp>): List<ImmutableProp>

    class Group(val name: String, val props: Set<@JvmSuppressWildcards ImmutableProp>) {

        private val hash: Int = name.hashCode() xor props.hashCode()

        override fun hashCode(): Int = hash

        override fun equals(other: Any?): Boolean {
            if (this === other) return true
            if (other == null || javaClass != other.javaClass) return false
            other as Group
            if (name != other.name) return false
            return props == other.props
        }

        override fun toString(): String =
            "KeyMatcher.Group{name='$name', props=$props}"
    }

    companion object {

        @JvmField
        val EMPTY: KeyMatcher = object : KeyMatcher {
            override fun toMap(): Map<String, Set<ImmutableProp>> =
                Collections.emptyMap<String, Set<ImmutableProp>>()

            override val allProps: List<ImmutableProp> = Collections.emptyList<ImmutableProp>()

            override fun match(entity: Any?): Group? = null

            override fun match(props: Iterable<@JvmSuppressWildcards ImmutableProp>): Group? = null

            override fun missedProps(props: Iterable<@JvmSuppressWildcards ImmutableProp>): List<ImmutableProp> =
                Collections.emptyList<ImmutableProp>()
        }

        @JvmStatic
        fun of(type: ImmutableType, map: Map<String, @JvmSuppressWildcards Set<ImmutableProp>>): KeyMatcher {
            if (map.isEmpty()) {
                return EMPTY
            }
            return KeyMatcherImpl(type, map)
        }
    }
}
