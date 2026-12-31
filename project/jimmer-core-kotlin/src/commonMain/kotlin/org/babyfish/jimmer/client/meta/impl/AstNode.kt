package org.babyfish.jimmer.client.meta.impl

import org.babyfish.jimmer.json.JsonIgnore

@Suppress("UNCHECKED_CAST")
abstract class AstNode<S> {

    private var _source: S? = null

    protected constructor(source: S?) {
        this._source = source
    }

    protected constructor() {}

    @get:JsonIgnore
    open var source: S
        get() = _source as S
        protected set(value) {
            _source = value
        }

    abstract fun accept(visitor: AstNodeVisitor<S>)
}
