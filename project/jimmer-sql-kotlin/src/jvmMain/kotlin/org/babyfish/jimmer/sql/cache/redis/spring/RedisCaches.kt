package org.babyfish.jimmer.sql.cache.redis.spring

import org.springframework.data.redis.connection.RedisConnectionFactory
import org.springframework.data.redis.core.RedisTemplate
import org.springframework.data.redis.serializer.RedisSerializer
import org.springframework.data.redis.serializer.SerializationException
import org.springframework.data.redis.serializer.StringRedisSerializer

/**
 * framework-related classes should not be included in the jimmer-sql module.<br></br>
 * <br></br>
 * Redis-related caching should be implemented through framework-specific extensions.
 * @see "org.babyfish.jimmer.spring.cache.RedisCaches(Provided by jimmer-spring-boot-starter)"
 */
@Deprecated("framework-related class")
class RedisCaches private constructor() {

    companion object {

        private val NOP_SERIALIZER: RedisSerializer<ByteArray> = object : RedisSerializer<ByteArray> {
            @Throws(SerializationException::class)
            override fun serialize(t: ByteArray?): ByteArray? = t

            @Throws(SerializationException::class)
            override fun deserialize(bytes: ByteArray?): ByteArray? = bytes
        }

        @JvmStatic
        fun cacheRedisTemplate(
            connectionFactory: RedisConnectionFactory
        ): RedisTemplate<String, ByteArray> {
            val template = RedisTemplate<String, ByteArray>()
            template.setConnectionFactory(connectionFactory)
            template.setKeySerializer(StringRedisSerializer.UTF_8)
            template.setValueSerializer(NOP_SERIALIZER)
            template.setHashKeySerializer(StringRedisSerializer.UTF_8)
            template.setHashValueSerializer(NOP_SERIALIZER)
            template.afterPropertiesSet()
            return template
        }
    }
}
