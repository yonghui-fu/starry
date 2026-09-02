package com.starry.common.config;

import com.fasterxml.jackson.annotation.JsonTypeInfo;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.SerializationFeature;
import com.fasterxml.jackson.databind.jsontype.BasicPolymorphicTypeValidator;
import com.fasterxml.jackson.datatype.jsr310.JavaTimeModule;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.data.redis.cache.RedisCacheConfiguration;
import org.springframework.data.redis.connection.RedisConnectionFactory;
import org.springframework.data.redis.core.RedisTemplate;
import org.springframework.data.redis.serializer.GenericJackson2JsonRedisSerializer;
import org.springframework.data.redis.serializer.RedisSerializationContext;
import org.springframework.data.redis.serializer.StringRedisSerializer;

import java.time.Duration;

/**
 * Redis 配置：key 用 String，value 用 JSON。
 * 各存储场景的序列化约定：
 * <ul>
 *   <li>RedisTemplate（RedisUtil 等手工操作）：JSON 带 @class 类型信息，白名单限制反序列化类型</li>
 *   <li>Spring Cache（@Cacheable）：同上，带 @class 类型信息</li>
 *   <li>对话上下文（ChatContextCache）：JSON 字符串（无类型信息），用全局 ObjectMapper + StringRedisTemplate，与本配置解耦</li>
 * </ul>
 */
@Configuration
public class RedisConfig {

    /**
     * Redis 专用的 ObjectMapper。
     * 开启默认类型信息（写入时嵌入 @class 字段），反序列化时才能还原为原始 Java 类型，
     * 否则 JSON 只能还原为 LinkedHashMap。
     */
    @Bean
    public ObjectMapper redisObjectMapper() {
        ObjectMapper mapper = new ObjectMapper();
        mapper.registerModule(new JavaTimeModule());
        mapper.disable(SerializationFeature.WRITE_DATES_AS_TIMESTAMPS);
        // 类型信息只放行本应用包和 JDK 常用类，避免反序列化任意类。
        // 注意：@JsonUnwrapped 的属性与类型信息冲突（Jackson 不支持），需要在属性上
        // 显式加 @JsonTypeInfo(use = Id.NONE) 豁免（见 ProviderListDTO.provider）。
        mapper.activateDefaultTyping(
                BasicPolymorphicTypeValidator.builder()
                        .allowIfSubType("com.starry")
                        .allowIfSubType("java.util")
                        .allowIfSubType("java.lang")
                        .allowIfSubType("java.time")
                        .allowIfSubType("java.math")
                        .build(),
                ObjectMapper.DefaultTyping.NON_FINAL,
                JsonTypeInfo.As.PROPERTY);
        return mapper;
    }

    /**
     * RedisTemplate。value 使用 GenericJackson2JsonRedisSerializer，
     * 写入时携带 @class 类型信息，读取时还原为原始类型。
     */
    @Bean
    public RedisTemplate<String, Object> redisTemplate(RedisConnectionFactory connectionFactory,
                                                        @Qualifier("redisObjectMapper") ObjectMapper redisObjectMapper) {
        RedisTemplate<String, Object> template = new RedisTemplate<>();
        template.setConnectionFactory(connectionFactory);

        StringRedisSerializer keySerializer = new StringRedisSerializer();
        GenericJackson2JsonRedisSerializer valueSerializer =
                new GenericJackson2JsonRedisSerializer(redisObjectMapper);

        template.setKeySerializer(keySerializer);
        template.setHashKeySerializer(keySerializer);
        template.setValueSerializer(valueSerializer);
        template.setHashValueSerializer(valueSerializer);
        template.afterPropertiesSet();
        return template;
    }

    /**
     * Spring Cache（@Cacheable/@CacheEvict）使用的 RedisCacheConfiguration。
     * value 与 RedisTemplate 统一用 JSON（带 @class 类型信息），便于排查且无 Serializable 约束。
     * 注意：Boot 检测到自定义 RedisCacheConfiguration bean 后不再叠加 yml 里的 TTL，需在这里显式读取；
     * key 前缀（key-prefix）仍由 Boot 在 CacheManager 层统一处理。
     */
    @Bean
    public RedisCacheConfiguration redisCacheConfiguration(
            @Qualifier("redisObjectMapper") ObjectMapper redisObjectMapper,
            @Value("${spring.cache.redis.time-to-live:30m}") Duration ttl) {
        return RedisCacheConfiguration.defaultCacheConfig()
                .entryTtl(ttl)
                .serializeValuesWith(RedisSerializationContext.SerializationPair.fromSerializer(
                        new GenericJackson2JsonRedisSerializer(redisObjectMapper)));
    }
}