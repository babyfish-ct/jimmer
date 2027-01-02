package org.babyfish.jimmer.sql.event.binlog

import org.babyfish.jimmer.json.Node
import org.babyfish.jimmer.meta.ImmutableProp

fun interface BinLogPropReader {

    fun read(prop: ImmutableProp, node: Node): Any?
}
