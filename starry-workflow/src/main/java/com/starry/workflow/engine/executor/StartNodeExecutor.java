package com.starry.workflow.engine.executor;

import com.starry.workflow.engine.ExecutionContext;
import com.starry.workflow.engine.NodeExecutor;
import com.starry.workflow.entity.WorkflowNode;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

/**
 * START 节点执行器
 * START 节点是工作流的入口点，不执行任何实际操作
 * ExecutionContext 在构造时已经初始化了 start.userMessage
 */
@Slf4j
@Component
public class StartNodeExecutor implements NodeExecutor {

    @Override
    public void execute(WorkflowNode node, Object config, ExecutionContext ctx) {
        // START 节点不做任何操作
        // start.userMessage 已在 ExecutionContext 构造时初始化
        log.info("[StartNode] workflow run started, userMessage available in context");
    }

    @Override
    public String nodeType() {
        return "START";
    }
}
