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
 * 条件节点执行器
 */
@Slf4j
@Component
public class ConditionNodeExecutor implements NodeExecutor {

    @Autowired
    ObjectMapper objectMapper;

    @Override
    public void execute(WorkflowNode node, Object config, ExecutionContext ctx) {
        NodeConfigParser.ConditionNodeConfig cfg =
                objectMapper.convertValue(config, NodeConfigParser.ConditionNodeConfig.class);

        String expression = cfg.expression() != null ? cfg.expression() : "";
        String outputVar = cfg.outputVariable() != null ? cfg.outputVariable() : "result";

        // 替换变量，得到实际值（如 "售后"、"true"、"false"）
        String resolved = ctx.resolve(expression).trim();

        // 简单布尔判断支持
        if ("true".equalsIgnoreCase(resolved)) {
            ctx.set(node.getNodeKey(), outputVar, "true");
        } else if ("false".equalsIgnoreCase(resolved)) {
            ctx.set(node.getNodeKey(), outputVar, "false");
        } else {
            // 字面量值，直接传出（如 "售前"、"售后"、"技术支持"）
            ctx.set(node.getNodeKey(), outputVar, resolved);
        }

        log.info("[ConditionNode] nodeKey={} expression='{}' → result='{}'",
                node.getNodeKey(), expression, resolved);
    }

    @Override
    public String nodeType() {
        return "CONDITION";
    }
}
