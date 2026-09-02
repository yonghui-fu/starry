package com.starry.workflow.engine.executor;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.starry.workflow.config.NodeConfigParser;
import com.starry.workflow.engine.ExecutionContext;
import com.starry.workflow.engine.NodeExecutor;
import com.starry.workflow.entity.WorkflowNode;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Component;

/**
 * END 节点执行器
 * END 节点是工作流的结束点
 * 负责将最后一个分支节点的输出写入到 outputVariable 指定的路径
 */
@Slf4j
@Component
public class EndNodeExecutor implements NodeExecutor {

    @Autowired
    ObjectMapper objectMapper;

    @Override
    public void execute(WorkflowNode node, Object config, ExecutionContext ctx) {
        // 解析 END 节点的配置
        NodeConfigParser.EndNodeConfig endConfig = null;
        try {
            endConfig = objectMapper.convertValue(config, NodeConfigParser.EndNodeConfig.class);
        } catch (Exception e) {
            log.warn("[EndNode] 解析 END 节点配置失败: {}", e.getMessage());
        }

        if (endConfig == null || endConfig.outputVariable() == null || endConfig.outputVariable().isEmpty()) {
            log.info("[EndNode] workflow run finished, no outputVariable configured");
            return;
        }

        // 从 context 中找到最后一个写入 .answer 的变量
        Object finalOutput = null;
        var allVars = ctx.snapshot();
        for (String key : allVars.keySet()) {
            if (key.endsWith(".answer")) {
                finalOutput = allVars.get(key);
                log.info("[EndNode] 找到最终输出: key={}, value={}", key, finalOutput);
                break;
            }
        }

        // 写入到 END 指定的 outputVariable
        if (finalOutput != null) {
            String[] parts = endConfig.outputVariable().split("\\.", 2);
            if (parts.length == 2) {
                ctx.set(parts[0], parts[1], finalOutput);
                log.info("[EndNode] 最终输出已写入: {}.{}", parts[0], parts[1]);
            }
        }

        log.info("[EndNode] workflow run finished");
    }

    @Override
    public String nodeType() {
        return "END";
    }
}
