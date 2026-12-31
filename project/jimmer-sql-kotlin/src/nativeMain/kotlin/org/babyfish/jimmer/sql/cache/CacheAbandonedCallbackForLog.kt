package org.babyfish.jimmer.sql.cache

import org.babyfish.jimmer.meta.ImmutableProp

class CacheAbandonedCallbackForLog : CacheAbandonedCallback {

    override fun abandoned(prop: ImmutableProp, reason: CacheAbandonedCallback.Reason) {
        println("!!!Jimmer warning!!!")
        println(
            "Property-level cache is abandoned.\n" +
                "\tProperty: " + prop +
                "\n\tReason: " + reason
        )
    }

    companion object {
        val INSTANCE: CacheAbandonedCallbackForLog = CacheAbandonedCallbackForLog()
    }
}
