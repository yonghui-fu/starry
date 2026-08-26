package com.starry.chat.cache;

import com.starry.chat.constant.ChatConstants;
import com.starry.chat.entity.ChatMessage;
import com.starry.chat.mapper.ChatMessageMapper;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.data.redis.core.RedisTemplate;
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
 */
@Slf4j
@Component
public class ChatContextCache {

    @Autowired
    private RedisTemplate<String, Object> redisTemplate;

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
            List<Object> raw = redisTemplate.opsForList().range(key, 0, limit - 1);
            if (raw != null && !raw.isEmpty()) {
                List<ChatMessage> messages = new ArrayList<>();
                for (Object item : raw) {
                    if (item instanceof ChatMessage msg) {
                        messages.add(msg);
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
            if (!messages.isEmpty()) {
                redisTemplate.opsForList().rightPushAll(key, messages);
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
     *
     * @param sessionId 会话 ID
     * @param message   已插入 DB 的消息
     */
    public void append(Long sessionId, ChatMessage message) {
        String key = cacheKey(sessionId);
        try {
            redisTemplate.opsForList().rightPush(key, message);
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
