package org.babyfish.jimmer.meta

interface KeyMatcher {

    fun toMap(): Map<String, Set<ImmutableProp>>

    val allProps: List<ImmutableProp>

    fun match(entity: Any?): Group?

    fun match(props: Iterable<ImmutableProp>): Group?

    fun matchedKeyProps(entity: Any?): Set<ImmutableProp> {
        val group = match(entity) ?: return emptySet()
        return group.props
    }

    fun getGroup(name: String): Group? {
        val props = toMap()[name] ?: return null
        return Group(name, props)
    }

    fun missedProps(props: Iterable<ImmutableProp>): List<ImmutableProp>

    class Group(val name: String, val props: Set<ImmutableProp>) {

        private val hash: Int = name.hashCode() xor props.hashCode()

        override fun hashCode(): Int = hash

        override fun equals(other: Any?): Boolean {
            if (this === other) return true
            if (other == null || this::class != other::class) return false
            other as Group
            if (name != other.name) return false
            return props == other.props
        }

        override fun toString(): String =
            "KeyMatcher.Group{name='$name', props=$props}"
    }

    companion object {

        val EMPTY: KeyMatcher = object : KeyMatcher {
            override fun toMap(): Map<String, Set<ImmutableProp>> = emptyMap()

            override val allProps: List<ImmutableProp> = emptyList()

            override fun match(entity: Any?): Group? = null

            override fun match(props: Iterable<ImmutableProp>): Group? = null

            override fun missedProps(props: Iterable<ImmutableProp>): List<ImmutableProp> = emptyList()
        }

        fun of(type: ImmutableType, map: Map<String, Set<ImmutableProp>>): KeyMatcher {
            if (map.isEmpty()) {
                return EMPTY
            }
            return KeyMatcherFactory.of(type, map)
        }
    }
}

expect object KeyMatcherFactory {
    fun of(type: ImmutableType, map: Map<String, Set<ImmutableProp>>): KeyMatcher
}
