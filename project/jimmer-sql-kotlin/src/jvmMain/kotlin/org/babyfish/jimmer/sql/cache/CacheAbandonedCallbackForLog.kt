package org.babyfish.jimmer.sql.cache

import org.babyfish.jimmer.meta.ImmutableProp
import org.slf4j.LoggerFactory

class CacheAbandonedCallbackForLog : CacheAbandonedCallback {

    override fun abandoned(prop: ImmutableProp, reason: CacheAbandonedCallback.Reason) {
        if (LOGGER.isWarnEnabled) {
            LOGGER.warn("!!!Jimmer warning!!!")
            LOGGER.warn(
                "Property-level cache is abandoned.\n" +
                    "\tProperty: " +
                    prop +
                    "\n\tReason: " +
                    reason
            )
        }
    }

    companion object {

        @JvmField
        val INSTANCE: CacheAbandonedCallbackForLog = CacheAbandonedCallbackForLog()

        private val LOGGER = LoggerFactory.getLogger(CacheAbandonedCallback::class.java)
    }
}
