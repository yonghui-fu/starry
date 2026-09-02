package com.starry.workflow.engine;

import com.starry.workflow.entity.WorkflowNode;

/**
 * 节点执行器接口
 */
public interface NodeExecutor {

    /**
     * 执行节点
     *
     * @param node   工作流节点
     * @param config 节点配置（JSON 反序列化后的对象）
     * @param ctx    执行上下文
     */
    void execute(WorkflowNode node, Object config, ExecutionContext ctx);

    /**
     * 返回节点类型
     */
    String nodeType();
}
