package com.starry;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.starry.agent.dto.AgentDetailDTO;
import com.starry.agent.entity.Agent;
import com.starry.common.config.RedisConfig;
import com.starry.common.dto.PageResult;
import com.starry.provider.dto.ProviderDetailDTO;
import com.starry.provider.dto.ProviderListDTO;
import com.starry.provider.entity.ModelConfig;
import com.starry.provider.entity.Provider;
import com.starry.provider.entity.ProviderHealth;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;

/**
 * 回归测试：所有进 Spring Cache（@Cacheable）的对象必须能通过 redisObjectMapper 的
 * 类型白名单校验。实体新增白名单之外的字段类型（如 BigDecimal）时，读缓存会抛
 * InvalidTypeIdException，本测试负责提前暴露。
 * 新增进缓存的对象类型时，在这里补一个用例。
 */
class RedisCacheRoundTripTest {

    private final ObjectMapper mapper = new RedisConfig().redisObjectMapper();

    @Test
    void agentDetailRoundTrip() throws Exception {
        Agent agent = new Agent();
        agent.setId(1L);
        agent.setName("测试 Agent");
        agent.setDescription("desc");
        agent.setSystemPrompt("prompt");
        agent.setModelConfigId(2L);
        agent.setTemperature(new BigDecimal("0.7"));
        agent.setMaxTokens(4096);
        agent.setMaxContextTurns(5);
        agent.setKnowledgeBaseId(3L);
        agent.setWorkflowId(4L);
        agent.setEnabled(1);
        agent.setCreatedAt(LocalDateTime.of(2026, 9, 2, 22, 0));
        agent.setUpdatedAt(agent.getCreatedAt());
        agent.setDeleted(0);

        assertRoundTrip(new AgentDetailDTO(agent,
                new ArrayList<>(List.of(new AgentDetailDTO.AgentToolVO(1L, "search", "mcp")))));
    }

    @Test
    void providerDetailRoundTrip() throws Exception {
        assertRoundTrip(new ProviderDetailDTO(provider(), new ArrayList<>(List.of(modelConfig())), health()));
    }

    @Test
    void providerPageRoundTrip() throws Exception {
        ProviderListDTO item = new ProviderListDTO(provider(), 1, "UP", new ArrayList<>(List.of(modelConfig())));
        PageResult<ProviderListDTO> sample = PageResult.of(new ArrayList<>(List.of(item)), 1L, 1, 20);
        // PageResult 无 equals，逐字段断言
        PageResult<?> back = (PageResult<?>) roundTrip(sample);
        assertEquals(sample.getList(), back.getList());
        assertEquals(sample.getTotal(), back.getTotal());
        assertEquals(sample.getPage(), back.getPage());
        assertEquals(sample.getPageSize(), back.getPageSize());
    }

    @Test
    void modelConfigPageRoundTrip() throws Exception {
        PageResult<ModelConfig> sample = PageResult.of(new ArrayList<>(List.of(modelConfig())), 1L, 1, 20);
        PageResult<?> back = (PageResult<?>) roundTrip(sample);
        assertEquals(sample.getList(), back.getList());
        assertEquals(sample.getTotal(), back.getTotal());
        assertEquals(sample.getPage(), back.getPage());
        assertEquals(sample.getPageSize(), back.getPageSize());
    }

    /**
     * 序列化 → 反序列化为 Object（与 Spring Cache 读路径一致，靠 @class 还原类型），
     * 断言值与原始对象相等。
     */
    private void assertRoundTrip(Object sample) throws Exception {
        assertEquals(sample, roundTrip(sample));
    }

    private Object roundTrip(Object sample) throws Exception {
        return mapper.readValue(mapper.writeValueAsString(sample), Object.class);
    }

    private Provider provider() {
        Provider provider = new Provider();
        provider.setId(1L);
        provider.setName("openai");
        provider.setType("OPENAI");
        provider.setBaseUrl("https://api.openai.com");
        Map<String, Object> authConfig = new HashMap<>();
        authConfig.put("apiKey", "sk-test");
        authConfig.put("timeout", 30);
        provider.setAuthConfig(authConfig);
        provider.setEnabled(1);
        provider.setCreatedAt(LocalDateTime.of(2026, 9, 1, 10, 0));
        provider.setUpdatedAt(provider.getCreatedAt());
        provider.setDeleted(0);
        return provider;
    }

    private ModelConfig modelConfig() {
        ModelConfig config = new ModelConfig();
        config.setId(2L);
        config.setProviderId(1L);
        config.setName("GPT-4o");
        config.setModelId("gpt-4o");
        config.setContextSize(128000);
        Map<String, Object> extraParams = new HashMap<>();
        extraParams.put("maxTokens", 4096);
        config.setExtraParams(extraParams);
        config.setEnabled(1);
        config.setCreatedAt(LocalDateTime.of(2026, 9, 1, 10, 1));
        config.setUpdatedAt(config.getCreatedAt());
        config.setDeleted(0);
        return config;
    }

    private ProviderHealth health() {
        ProviderHealth health = new ProviderHealth();
        health.setId(1L);
        health.setProviderId(1L);
        health.setStatus("UP");
        health.setLastCheckAt(LocalDateTime.of(2026, 9, 2, 21, 30));
        health.setLastSuccessAt(health.getLastCheckAt());
        health.setFailCount(0);
        health.setLatencyMs(120);
        health.setUpdatedAt(health.getLastCheckAt());
        return health;
    }
}
