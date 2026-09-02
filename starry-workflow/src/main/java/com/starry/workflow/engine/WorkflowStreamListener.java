package com.starry.workflow.engine;

/**
 * 工作流执行流式监听器。
 * 执行引擎在执行最终输出节点（END 节点 outputVariable 引用的 LLM 节点）时，
 * 将增量文本回调给调用方，由调用方决定如何推送（如 SSE）。
 */
@FunctionalInterface
public interface WorkflowStreamListener {

    /**
     * 最终输出节点的 LLM 增量文本。
     *
     * @param delta 增量文本，非空
     */
    void onDelta(String delta);
}
