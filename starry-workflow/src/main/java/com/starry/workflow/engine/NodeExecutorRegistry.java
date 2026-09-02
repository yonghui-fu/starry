package com.starry.workflow.engine;

import com.starry.common.exception.BizException;
import com.starry.common.exception.ErrorCode;
import jakarta.annotation.PostConstruct;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Component;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * 节点执行器注册中心
 */
@Slf4j
@Component
public class NodeExecutorRegistry {

    @Autowired
    List<NodeExecutor> executors;

    private final Map<String, NodeExecutor> executorMap = new HashMap<>();

    @PostConstruct
    public void init() {
        for (NodeExecutor executor : executors) {
            executorMap.put(executor.nodeType(), executor);
            log.info("[NodeExecutorRegistry] Registered executor: {}", executor.nodeType());
        }
    }

    /**
     * 根据节点类型获取执行器
     *
     * @param nodeType 节点类型
     * @return 对应的执行器
     * @throws BizException 未知的节点类型
     */
    public NodeExecutor get(String nodeType) {
        NodeExecutor executor = executorMap.get(nodeType);
        if (executor == null) {
            throw new BizException(ErrorCode.PARAM_ERROR, "Unknown node type: " + nodeType);
        }
        return executor;
    }
}
