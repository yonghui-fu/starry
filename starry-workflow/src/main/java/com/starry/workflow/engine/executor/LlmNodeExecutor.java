package com.starry.workflow.engine.executor;

import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.starry.common.dto.ChatRequest;
import com.starry.common.dto.ChatResponse;
import com.starry.provider.adapter.ProviderAdapter;
import com.starry.provider.adapter.ProviderAdapterFactory;
import com.starry.provider.entity.ModelConfig;
import com.starry.provider.entity.Provider;
import com.starry.provider.mapper.ModelConfigMapper;
import com.starry.provider.mapper.ProviderMapper;
import com.starry.workflow.engine.ExecutionContext;
import com.starry.workflow.engine.NodeExecutor;
import com.starry.workflow.entity.WorkflowNode;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Component;

import java.util.List;

/**
 * LLM 节点执行器
 */
@Slf4j
@Component
public class LlmNodeExecutor implements NodeExecutor {

    @Autowired
    ModelConfigMapper modelConfigMapper;
    @Autowired
    ProviderMapper providerMapper;
    @Autowired
    ProviderAdapterFactory providerAdapterFactory;
    @Autowired
    ObjectMapper objectMapper;

    @Override
    public void execute(WorkflowNode node, Object config, ExecutionContext ctx) {
        LlmNodeConfig cfg = objectMapper.convertValue(config, LlmNodeConfig.class);

        ModelConfig modelConfig = modelConfigMapper.selectById(cfg.modelConfigId);
        if (modelConfig == null || modelConfig.getDeleted() != 0) {
            throw new RuntimeException("Model config not found: " + cfg.modelConfigId);
        }

        Provider provider = providerMapper.selectById(modelConfig.getProviderId());
        if (provider == null || provider.getDeleted() != 0) {
            throw new RuntimeException("Provider not found: " + modelConfig.getProviderId());
        }

        // 解析系统提示词（模板变量）
        String resolvedPrompt = ctx.resolve(cfg.prompt != null ? cfg.prompt : "");
        // 获取用户原始输入
        String userMessage = ctx.resolve("{{start.userMessage}}");

        // 构造消息：system + user
        ChatRequest.Message systemMsg = new ChatRequest.Message("system",
                resolvedPrompt.isBlank() ? "你是一个有帮助的助手。" : resolvedPrompt);
        ChatRequest.Message userMsg = new ChatRequest.Message("user", userMessage);

        ChatRequest request = new ChatRequest(
                modelConfig.getModelId(),
                List.of(systemMsg, userMsg),
                null,
                null
        );

        log.info("[LlmNode] nodeKey={} prompt={}...", node.getNodeKey(),
                resolvedPrompt.length() > 30 ? resolvedPrompt.substring(0, 30) : resolvedPrompt);

        ProviderAdapter adapter = providerAdapterFactory.getAdapter(provider);

        // 最终输出节点走流式调用，逐增量推送给监听器；其他节点保持同步调用
        if (ctx.isFinalOutput(node.getNodeKey()) && ctx.getListener() != null) {
            streamToContext(node, cfg, ctx, adapter, request, provider);
        } else {
            ChatResponse response = adapter.chat(request, provider);
            ctx.set(node.getNodeKey(), cfg.outputVariable, response.content());
            if (response.completionTokens() != null) {
                ctx.addTokens(response.completionTokens());
            }
        }
        log.info("[LlmNode] nodeKey={} output={}", node.getNodeKey(), cfg.outputVariable);
    }

    /**
     * 流式调用 LLM：增量实时推送给监听器，结束后将完整内容写入上下文。
     */
    private void streamToContext(WorkflowNode node, LlmNodeConfig cfg, ExecutionContext ctx,
                                 ProviderAdapter adapter, ChatRequest request, Provider provider) {
        StringBuilder full = new StringBuilder();
        adapter.streamChat(request, provider, (delta, finalResponse) -> {
            if (finalResponse != null) {
                String content = full.toString();
                // 兜底：部分模型流式过程可能不返回增量，退回最终响应的完整内容
                if (content.isEmpty()) {
                    content = finalResponse.content() != null ? finalResponse.content() : "";
                }
                ctx.set(node.getNodeKey(), cfg.outputVariable, content);
                if (finalResponse.completionTokens() != null) {
                    ctx.addTokens(finalResponse.completionTokens());
                }
                return;
            }
            if (delta != null && !delta.isEmpty()) {
                full.append(delta);
                ctx.getListener().onDelta(delta);
            }
        });
    }

    @Override
    public String nodeType() {
        return "LLM";
    }

    public record LlmNodeConfig(
            Long modelConfigId,
            String prompt,
            String outputVariable
    ) {}
}
