package org.babyfish.jimmer.meta

class Dependency {

    val props: List<ImmutableProp>

    constructor(props: List<ImmutableProp>) {
        this.props = props
    }

    constructor(vararg props: ImmutableProp) {
        this.props = props.toList()
    }

    override fun equals(other: Any?): Boolean {
        if (this === other) return true
        if (other !is Dependency) return false
        return props == other.props
    }

    override fun hashCode(): Int = props.hashCode()

    override fun toString(): String = "Dependency{props=$props}"
}
