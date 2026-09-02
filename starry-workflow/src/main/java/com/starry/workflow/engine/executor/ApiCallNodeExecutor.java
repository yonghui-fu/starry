package com.starry.workflow.engine.executor;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.starry.common.http.LlmHttpClient;
import com.starry.workflow.engine.ExecutionContext;
import com.starry.workflow.engine.NodeExecutor;
import com.starry.workflow.entity.WorkflowNode;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Component;

import java.util.Map;

/**
 * API 调用节点执行器
 */
@Slf4j
@Component
public class ApiCallNodeExecutor implements NodeExecutor {

    @Autowired
    LlmHttpClient httpClient;
    @Autowired
    ObjectMapper objectMapper;

    @Override
    @SuppressWarnings("unchecked")
    public void execute(WorkflowNode node, Object config, ExecutionContext ctx) {
        ApiCallConfig cfg = objectMapper.convertValue(config, ApiCallConfig.class);

        String url = ctx.resolve(cfg.url);

        Map<String, String> headers = null;
        if (cfg.headers != null) {
            headers = (Map<String, String>) cfg.headers;
            headers = headers.entrySet().stream()
                    .collect(java.util.stream.Collectors.toMap(
                            Map.Entry::getKey,
                            e -> ctx.resolve(e.getValue())
                    ));
        }

        String body = cfg.body != null ? ctx.resolve(cfg.body) : null;

        String responseBody;
        if ("GET".equalsIgnoreCase(cfg.method)) {
            responseBody = httpClient.get(url, headers, null);
        } else {
            responseBody = httpClient.post(url, headers, body);
        }

        ctx.set(node.getNodeKey(), cfg.outputVariable, responseBody);
        log.info("[ApiCallNode] nodeKey={} method={} url={}", node.getNodeKey(), cfg.method, url);
    }

    @Override
    public String nodeType() {
        return "HTTP";
    }

    public record ApiCallConfig(
            String url,
            String method,
            Map<String, String> headers,
            String body,
            String outputVariable
    ) {}
}
