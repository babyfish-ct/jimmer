package org.babyfish.jimmer.sql.ast

import org.babyfish.jimmer.lang.OldChain

interface NativeContext {

    @OldChain
    fun expression(expression: Expression<*>): NativeContext

    @OldChain
    fun value(value: Any): NativeContext
}
