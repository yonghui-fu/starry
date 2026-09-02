package com.starry.workflow.engine;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.starry.common.exception.BizException;
import com.starry.common.exception.ErrorCode;
import com.starry.workflow.config.NodeConfigParser;
import com.starry.workflow.entity.Workflow;
import com.starry.workflow.entity.WorkflowEdge;
import com.starry.workflow.entity.WorkflowNode;
import com.starry.workflow.entity.WorkflowNodeRun;
import com.starry.workflow.entity.WorkflowRun;
import com.starry.workflow.mapper.WorkflowEdgeMapper;
import com.starry.workflow.mapper.WorkflowMapper;
import com.starry.workflow.mapper.WorkflowNodeMapper;
import com.starry.workflow.mapper.WorkflowNodeRunMapper;
import com.starry.workflow.mapper.WorkflowRunMapper;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Component;

import java.time.LocalDateTime;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * 工作流执行引擎
 */
@Slf4j
@Component
public class WorkflowEngine {

    private static final int MAX_STEPS = 50;
    private static final String STATUS_RUNNING = "RUNNING";
    private static final String STATUS_SUCCESS = "SUCCESS";
    private static final String STATUS_FAILED = "FAILED";
    private static final String NODE_TYPE_CONDITION = "CONDITION";

    @Autowired
    WorkflowMapper workflowMapper;
    @Autowired
    WorkflowNodeMapper workflowNodeMapper;
    @Autowired
    WorkflowEdgeMapper workflowEdgeMapper;
    @Autowired
    WorkflowRunMapper workflowRunMapper;
    @Autowired
    WorkflowNodeRunMapper workflowNodeRunMapper;
    @Autowired
    NodeExecutorRegistry executorRegistry;
    @Autowired
    ObjectMapper objectMapper;

    /**
     * 执行工作流（不流式）
     *
     * @param workflowId  工作流 ID
     * @param userMessage 用户消息
     * @return 工作流执行记录
     */
    public WorkflowRun execute(Long workflowId, String userMessage) {
        return execute(workflowId, userMessage, null);
    }

    /**
     * 执行工作流
     *
     * <p>注意：不加 {@code @Transactional}。执行过程包含远程 LLM 调用，
     * 如果包在事务里会长时间占用数据库连接和行锁。执行记录逐条独立提交，
     * 执行中崩溃最多留下中间状态记录，不影响业务数据。</p>
     *
     * @param workflowId  工作流 ID
     * @param userMessage 用户消息
     * @param listener    流式监听器，null 表示不流式；非 null 时最终输出节点（LLM）的
     *                    增量文本会实时回调给调用方
     * @return 工作流执行记录
     */
    public WorkflowRun execute(Long workflowId, String userMessage, WorkflowStreamListener listener) {
        long startTime = System.currentTimeMillis();

        // 1. 加载工作流定义
        Workflow workflow = workflowMapper.selectById(workflowId);
        if (workflow == null || workflow.getDeleted() != 0) {
            throw new BizException(ErrorCode.WORKFLOW_NOT_FOUND);
        }

        // 2. 加载节点和边，构建映射
        List<WorkflowNode> nodes = workflowNodeMapper.selectList(
                new LambdaQueryWrapper<WorkflowNode>()
                        .eq(WorkflowNode::getWorkflowId, workflowId)
                        .eq(WorkflowNode::getDeleted, 0)
        );

        List<WorkflowEdge> edges = workflowEdgeMapper.selectList(
                new LambdaQueryWrapper<WorkflowEdge>()
                        .eq(WorkflowEdge::getWorkflowId, workflowId)
                        .eq(WorkflowEdge::getDeleted, 0)
                        // 按 id 排序，保证条件边匹配顺序确定
                        .orderByAsc(WorkflowEdge::getId)
        );

        Map<String, WorkflowNode> nodeMap = new LinkedHashMap<>();
        for (WorkflowNode node : nodes) {
            nodeMap.put(node.getNodeKey(), node);
        }

        Map<String, List<WorkflowEdge>> outEdgesMap = new LinkedHashMap<>();
        for (WorkflowEdge edge : edges) {
            outEdgesMap.computeIfAbsent(edge.getSourceNodeKey(), k -> new java.util.ArrayList<>()).add(edge);
        }

        // 3. 校验 START 节点
        WorkflowNode startNode = nodeMap.get("START");
        if (startNode == null) {
            throw new BizException(ErrorCode.PARAM_ERROR, "工作流缺少 START 节点");
        }
        if (!"START".equals(startNode.getType())) {
            throw new BizException(ErrorCode.PARAM_ERROR, "START 节点的类型必须为 START");
        }

        // 校验 END 节点（如果存在）
        WorkflowNode endNode = nodeMap.get("END");
        if (endNode != null && !"END".equals(endNode.getType())) {
            throw new BizException(ErrorCode.PARAM_ERROR, "END 节点的类型必须为 END");
        }

        // 提前解析 END 配置：确定最终输出节点（用于流式），执行结束后直接取最终输出
        NodeConfigParser.NodeConfig endConfig = null;
        if (endNode != null && endNode.getConfig() != null) {
            endConfig = parseConfig(endNode);
        }

        // 4. 创建执行记录
        WorkflowRun run = new WorkflowRun();
        run.setWorkflowId(workflowId);
        run.setStatus(STATUS_RUNNING);
        run.setInput(Map.of("userMessage", userMessage));
        run.setDeleted(0);
        workflowRunMapper.insert(run);

        // 5. 创建执行上下文
        ExecutionContext ctx = new ExecutionContext(run.getId(), userMessage);
        ctx.setListener(listener);
        if (endConfig != null && endConfig.outputVariable() != null) {
            String[] parts = endConfig.outputVariable().split("\\.", 2);
            if (parts.length == 2) {
                ctx.setFinalOutputNodeKey(parts[0]);
            }
        }

        // 6. 线性执行循环
        String currentKey = "START";
        int stepCount = 0;
        boolean endReached = false;

        try {
            while (currentKey != null && stepCount < MAX_STEPS) {
                stepCount++;

                WorkflowNode node = nodeMap.get(currentKey);
                if (node == null) {
                    throw new BizException(ErrorCode.PARAM_ERROR, "目标节点不存在: " + currentKey);
                }

                // 创建节点执行记录
                WorkflowNodeRun nodeRun = createNodeRun(run.getId(), node);

                try {
                    // 执行节点
                    Object config = node.getConfig();
                    executorRegistry.get(node.getType()).execute(node, config, ctx);

                    // 执行成功，更新节点记录
                    nodeRun.setStatus(STATUS_SUCCESS);
                    nodeRun.setOutputs(ctx.snapshot());
                    nodeRun.setFinishedAt(LocalDateTime.now());
                    saveNodeRun(nodeRun);

                    // END 节点执行完毕后退出循环
                    if ("END".equals(node.getType())) {
                        endReached = true;
                        break;
                    }

                } catch (Exception e) {
                    // 节点执行失败
                    nodeRun.setStatus(STATUS_FAILED);
                    nodeRun.setError(e.getMessage());
                    nodeRun.setFinishedAt(LocalDateTime.now());
                    saveNodeRun(nodeRun);

                    // 更新工作流状态
                    run.setStatus(STATUS_FAILED);
                    run.setError(e.getMessage());
                    run.setElapsedMs((int) (System.currentTimeMillis() - startTime));
                    run.setFinishedAt(LocalDateTime.now());
                    workflowRunMapper.updateById(run);

                    throw new BizException(ErrorCode.WORKFLOW_EXECUTION_FAILED, "节点执行失败: " + e.getMessage());
                }

                // 找下一节点（路由失败时标记整个工作流失败）
                try {
                    currentKey = findNext(node, ctx, outEdgesMap);
                } catch (Exception e) {
                    run.setStatus(STATUS_FAILED);
                    run.setError(e.getMessage());
                    run.setElapsedMs((int) (System.currentTimeMillis() - startTime));
                    run.setFinishedAt(LocalDateTime.now());
                    workflowRunMapper.updateById(run);
                    throw e;
                }
            }

            // 检查步数超限（已到达 END 节点则不算超限）
            if (!endReached && stepCount >= MAX_STEPS) {
                run.setStatus(STATUS_FAILED);
                run.setError("执行步数超过限制 " + MAX_STEPS + "，可能存在死循环");
                run.setElapsedMs((int) (System.currentTimeMillis() - startTime));
                run.setFinishedAt(LocalDateTime.now());
                workflowRunMapper.updateById(run);
                throw new BizException(ErrorCode.PARAM_ERROR, "执行步数超限");
            }

            // 获取 END 节点的 outputVariable（配置已提前解析）
            Object finalOutput = null;
            if (endNode != null) {
                if (endConfig != null && endConfig.outputVariable() != null) {
                    String[] parts = endConfig.outputVariable().split("\\.", 2);
                    if (parts.length == 2) {
                        finalOutput = ctx.get(parts[0], parts[1]);
                        if (finalOutput == null) {
                            log.warn("[WorkflowEngine] END 节点的 outputVariable {}.{} 未在上下文中找到",
                                    parts[0], parts[1]);
                        }
                    }
                } else {
                    log.warn("[WorkflowEngine] END 节点未配置 outputVariable");
                }
            }

            // 更新工作流为成功
            run.setStatus(STATUS_SUCCESS);
            Map<String, Object> output = new LinkedHashMap<>();
            output.put("totalTokens", ctx.getTotalTokens());
            if (finalOutput != null) {
                output.put("result", finalOutput);
            }
            run.setOutput(output);
            run.setElapsedMs((int) (System.currentTimeMillis() - startTime));
            run.setFinishedAt(LocalDateTime.now());
            workflowRunMapper.updateById(run);

        } catch (BizException e) {
            // 已经是 BizException，直接抛出
            throw e;
        } catch (Exception e) {
            // 未知异常
            run.setStatus(STATUS_FAILED);
            run.setError(e.getMessage());
            run.setElapsedMs((int) (System.currentTimeMillis() - startTime));
            run.setFinishedAt(LocalDateTime.now());
            workflowRunMapper.updateById(run);
            throw new BizException(ErrorCode.INTERNAL_ERROR, "工作流执行异常: " + e.getMessage());
        }

        return run;
    }

    /**
     * 找下一节点
     */
    private String findNext(WorkflowNode node, ExecutionContext ctx,
                            Map<String, List<WorkflowEdge>> outEdgesMap) {
        List<WorkflowEdge> outEdges = outEdgesMap.get(node.getNodeKey());
        if (outEdges == null || outEdges.isEmpty()) {
            return null;
        }

        // CONDITION 节点：根据 outputVariable 的值匹配
        if (NODE_TYPE_CONDITION.equals(node.getType())) {
            NodeConfigParser.ConditionNodeConfig cfg =
                    objectMapper.convertValue(node.getConfig(), NodeConfigParser.ConditionNodeConfig.class);
            Object val = ctx.get(node.getNodeKey(), cfg.outputVariable());
            String condStr = val != null ? String.valueOf(val) : null;

            if (condStr != null) {
                // 先精确匹配，再包含匹配：避免条件词之间的包含关系导致路由不稳定
                for (WorkflowEdge edge : outEdges) {
                    if (edge.getConditionExpr() != null
                            && condStr.equalsIgnoreCase(edge.getConditionExpr())) {
                        return edge.getTargetNodeKey();
                    }
                }
                for (WorkflowEdge edge : outEdges) {
                    if (edge.getConditionExpr() != null
                            && condStr.toLowerCase().contains(edge.getConditionExpr().toLowerCase())) {
                        return edge.getTargetNodeKey();
                    }
                }
            }
            // 没有匹配，找 null 默认边作为 fallback
            for (WorkflowEdge edge : outEdges) {
                if (edge.getConditionExpr() == null || edge.getConditionExpr().isBlank()) {
                    return edge.getTargetNodeKey();
                }
            }
            // 无默认边且未匹配：抛出异常，避免静默终止导致空输出
            throw new BizException(ErrorCode.WORKFLOW_CONDITION_NO_MATCH,
                    "条件节点 " + node.getNodeKey() + " 的输出 '" + condStr + "' 未匹配到任何分支");
        }

        // 其他节点：优先找无条件边，否则取第一条
        return outEdges.stream()
                .filter(e -> e.getConditionExpr() == null || e.getConditionExpr().isEmpty())
                .findFirst()
                .map(WorkflowEdge::getTargetNodeKey)
                .orElse(outEdges.get(0).getTargetNodeKey());
    }

    private WorkflowNodeRun createNodeRun(Long workflowRunId, WorkflowNode node) {
        WorkflowNodeRun nodeRun = new WorkflowNodeRun();
        nodeRun.setWorkflowRunId(workflowRunId);
        nodeRun.setNodeKey(node.getNodeKey());
        nodeRun.setNodeType(node.getType());
        nodeRun.setStatus(STATUS_RUNNING);
        nodeRun.setDeleted(0);
        workflowNodeRunMapper.insert(nodeRun);
        return nodeRun;
    }

    private void saveNodeRun(WorkflowNodeRun nodeRun) {
        try {
            workflowNodeRunMapper.updateById(nodeRun);
        } catch (Exception e) {
            log.warn("[WorkflowEngine] 保存节点执行记录失败: {}", e.getMessage());
        }
    }

    private NodeConfigParser.NodeConfig parseConfig(WorkflowNode node) {
        try {
            return new NodeConfigParser(objectMapper).parse(node.getType(), node.getConfig());
        } catch (Exception e) {
            return null;
        }
    }
}
