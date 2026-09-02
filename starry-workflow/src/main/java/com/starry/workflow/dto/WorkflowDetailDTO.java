package com.starry.workflow.dto;

import com.starry.workflow.entity.Workflow;
import com.starry.workflow.entity.WorkflowEdge;
import com.starry.workflow.entity.WorkflowNode;
import lombok.Getter;
import lombok.RequiredArgsConstructor;

import java.time.LocalDateTime;
import java.util.List;

/**
 * 工作流详情 DTO，包含完整节点和边
 */
@Getter
@RequiredArgsConstructor
public class WorkflowDetailDTO {

    private final Long id;
    private final String name;
    private final String description;
    private final String status;
    private final LocalDateTime createdAt;
    private final LocalDateTime updatedAt;
    private final List<NodeDTO> nodes;
    private final List<EdgeDTO> edges;

    /**
     * 节点 DTO
     */
    @Getter
    @RequiredArgsConstructor
    public static class NodeDTO {
        private final String nodeKey;
        private final String type;
        private final String name;
        private final Object config;
    }

    /**
     * 边 DTO
     */
    @Getter
    @RequiredArgsConstructor
    public static class EdgeDTO {
        private final String sourceNodeKey;
        private final String targetNodeKey;
        private final String conditionExpr;
    }

    /**
     * 从实体构建详情 DTO
     */
    public static WorkflowDetailDTO from(Workflow workflow, List<WorkflowNode> nodes, List<WorkflowEdge> edges) {
        List<NodeDTO> nodeDTOs = nodes.stream()
                .map(n -> new NodeDTO(n.getNodeKey(), n.getType(), n.getName(), n.getConfig()))
                .toList();

        List<EdgeDTO> edgeDTOs = edges.stream()
                .map(e -> new EdgeDTO(e.getSourceNodeKey(), e.getTargetNodeKey(), e.getConditionExpr()))
                .toList();

        return new WorkflowDetailDTO(
                workflow.getId(),
                workflow.getName(),
                workflow.getDescription(),
                workflow.getStatus(),
                workflow.getCreatedAt(),
                workflow.getUpdatedAt(),
                nodeDTOs,
                edgeDTOs
        );
    }
}
