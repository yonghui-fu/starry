package com.starry.chat.cache;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.starry.chat.constant.ChatConstants;
import com.starry.chat.entity.ChatMessage;
import com.starry.chat.mapper.ChatMessageMapper;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.concurrent.TimeUnit;

/**
 * 会话上下文缓存。
 * <ul>
 *   <li>写：INSERT MySQL 同时 RPUSH 到 Redis（两边同时写）</li>
 *   <li>读：只读 Redis，miss 时从 MySQL 加载并回填（Cache-Aside）</li>
 *   <li>过期：Redis TTL 到期自动清理，下次 miss 从 MySQL 重新加载</li>
 * </ul>
 * 每条消息以 JSON 字符串存储（不带 @class 类型信息），读取时显式反序列化为
 * ChatMessage。与 Spring Cache 的 @class 白名单（见 RedisConfig）解耦，
 * 实体字段类型不受白名单限制。
 */
@Slf4j
@Component
public class ChatContextCache {

    @Autowired
    private StringRedisTemplate redisTemplate;

    @Autowired
    private ObjectMapper objectMapper;

    @Autowired
    private ChatMessageMapper chatMessageMapper;

    /**
     * 从 Redis 加载上下文消息列表。
     * miss 时查 MySQL 并回填 Redis。
     *
     * @param sessionId 会话 ID
     * @param maxContextTurns 最大上下文轮数（每轮=user+assistant两条）
     * @return 消息列表（升序，最旧在前）
     */
    public List<ChatMessage> load(Long sessionId, int maxContextTurns) {
        String key = cacheKey(sessionId);
        int limit = maxContextTurns * 2;

        try {
            List<String> raw = redisTemplate.opsForList().range(key, 0, limit - 1);
            if (raw != null && !raw.isEmpty()) {
                List<ChatMessage> messages = new ArrayList<>();
                for (String json : raw) {
                    try {
                        messages.add(objectMapper.readValue(json, ChatMessage.class));
                    } catch (Exception e) {
                        log.warn("[ChatContext] skip corrupted cache item sessionId={}: {}",
                                sessionId, e.getMessage());
                    }
                }
                if (!messages.isEmpty()) {
                    log.debug("[ChatContext] cache hit sessionId={}, count={}", sessionId, messages.size());
                    return messages;
                }
            }
        } catch (Exception e) {
            log.warn("[ChatContext] redis read failed, fall through to DB. sessionId={}: {}",
                    sessionId, e.getMessage());
            // Redis 异常，清掉 key 让下次正常走 Cache-Aside
            try {
                redisTemplate.delete(key);
            } catch (Exception ignored) {}
        }

        // Cache miss：从 MySQL 加载并回填
        log.debug("[ChatContext] cache miss sessionId={}, loading from DB", sessionId);
        List<ChatMessage> messages = chatMessageMapper.selectRecentBySessionId(sessionId, limit);
        // 反转成升序（DB 查询是 DESC，最新的在前）
        Collections.sort(messages, java.util.Comparator.comparing(
                com.starry.common.entity.BaseEntity::getCreatedAt));

        try {
            redisTemplate.delete(key);
            if (!messages.isEmpty()) {
                for (ChatMessage msg : messages) {
                    redisTemplate.opsForList().rightPush(key, objectMapper.writeValueAsString(msg));
                }
                // 滑动窗口：只保留最新的一条
                redisTemplate.opsForList().trim(key, -limit, -1);
                redisTemplate.expire(key, ChatConstants.TTL_HOURS, TimeUnit.HOURS);
            }
        } catch (Exception e) {
            log.warn("[ChatContext] redis write back failed sessionId={}: {}", sessionId, e.getMessage());
        }

        return messages;
    }

    /**
     * 追加消息到 Redis（两边同时写时调用）。
     * MySQL 由调用方负责 INSERT，这里只管 Redis。
     * 超过 maxContextTurns 限制时，移除最旧的消息保持窗口大小。
     *
     * @param sessionId 会话 ID
     * @param message   已插入 DB 的消息
     * @param maxContextTurns 最大上下文轮数
     */
    public void append(Long sessionId, ChatMessage message, int maxContextTurns) {
        String key = cacheKey(sessionId);
        int maxSize = maxContextTurns * 2;
        try {
            // 先移除最旧的消息，保证窗口大小不超过限制
            Long size = redisTemplate.opsForList().size(key);
            if (size != null && size >= maxSize) {
                redisTemplate.opsForList().leftPop(key);
            }
            redisTemplate.opsForList().rightPush(key, objectMapper.writeValueAsString(message));
            redisTemplate.expire(key, ChatConstants.TTL_HOURS, TimeUnit.HOURS);
        } catch (Exception e) {
            log.warn("[ChatContext] append failed sessionId={}: {}", sessionId, e.getMessage());
        }
    }

    /**
     * 清除会话上下文缓存。
     */
    public void clear(Long sessionId) {
        try {
            redisTemplate.delete(cacheKey(sessionId));
        } catch (Exception e) {
            log.warn("[ChatContext] clear failed sessionId={}: {}", sessionId, e.getMessage());
        }
    }

    private String cacheKey(Long sessionId) {
        return ChatConstants.CONTEXT_KEY_PREFIX + sessionId;
    }
}
