package com.starry.workflow.service.impl;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.starry.common.dto.PageResult;
import com.starry.common.exception.BizException;
import com.starry.common.exception.ErrorCode;
import com.starry.workflow.dto.WorkflowCreateRequest;
import com.starry.workflow.dto.WorkflowDetailDTO;
import com.starry.workflow.dto.WorkflowListDTO;
import com.starry.workflow.dto.WorkflowUpdateRequest;
import com.starry.workflow.entity.Workflow;
import com.starry.workflow.entity.WorkflowEdge;
import com.starry.workflow.entity.WorkflowNode;
import com.starry.workflow.mapper.WorkflowMapper;
import com.starry.workflow.service.WorkflowEdgeService;
import com.starry.workflow.service.WorkflowNodeService;
import com.starry.workflow.service.WorkflowService;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

/**
 * 工作流 Service 实现
 */
@Service
public class WorkflowServiceImpl implements WorkflowService {

    @Autowired
    WorkflowMapper workflowMapper;

    @Autowired
    WorkflowNodeService workflowNodeService;

    @Autowired
    WorkflowEdgeService workflowEdgeService;

    // ========== 创建 ==========

    @Override
    @Transactional(rollbackFor = Exception.class)
    public WorkflowDetailDTO create(WorkflowCreateRequest request) {
        // 1. 校验名称不重复
        Long count = workflowMapper.selectCount(
                new LambdaQueryWrapper<Workflow>()
                        .eq(Workflow::getName, request.name())
                        .eq(Workflow::getDeleted, 0)
        );
        if (count > 0) {
            throw new BizException(ErrorCode.WORKFLOW_NAME_DUPLICATE);
        }

        // 2. 写入 workflow 表
        Workflow workflow = new Workflow();
        workflow.setName(request.name());
        workflow.setDescription(request.description() != null ? request.description() : "");
        workflow.setStatus(request.status() != null ? request.status() : "DRAFT");
        workflowMapper.insert(workflow);

        // 3. 批量写入 nodes
        List<WorkflowNode> nodes = request.nodes().stream()
                .map(n -> {
                    WorkflowNode node = new WorkflowNode();
                    node.setWorkflowId(workflow.getId());
                    node.setNodeKey(n.nodeKey());
                    node.setType(n.type());
                    node.setName(n.name() != null ? n.name() : "");
                    node.setConfig(n.config());
                    return node;
                })
                .toList();
        if (!nodes.isEmpty()) {
            workflowNodeService.saveBatch(nodes);
        }

        // 4. 批量写入 edges
        List<WorkflowEdge> edges = request.edges() != null
                ? request.edges().stream()
                        .map(e -> {
                            WorkflowEdge edge = new WorkflowEdge();
                            edge.setWorkflowId(workflow.getId());
                            edge.setSourceNodeKey(e.sourceNodeKey());
                            edge.setTargetNodeKey(e.targetNodeKey());
                            edge.setConditionExpr(e.conditionExpr());
                            return edge;
                        })
                        .toList()
                : List.of();
        if (!edges.isEmpty()) {
            workflowEdgeService.saveBatch(edges);
        }

        return WorkflowDetailDTO.from(workflow, nodes, edges);
    }

    // ========== 分页查询 ==========

    @Override
    public PageResult<WorkflowListDTO> page(Integer page, Integer pageSize, String name, String status) {
        LambdaQueryWrapper<Workflow> wrapper = new LambdaQueryWrapper<>();
        if (name != null && !name.isBlank()) {
            wrapper.like(Workflow::getName, name);
        }
        if (status != null && !status.isBlank()) {
            wrapper.eq(Workflow::getStatus, status);
        }
        wrapper.eq(Workflow::getDeleted, 0);
        wrapper.orderByDesc(Workflow::getCreatedAt);

        Page<Workflow> p = new Page<>(page, pageSize);
        Page<Workflow> result = workflowMapper.selectPage(p, wrapper);

        List<WorkflowListDTO> dtoList = result.getRecords().stream()
                .map(WorkflowListDTO::from)
                .toList();

        return PageResult.of(dtoList, result.getTotal(), (int) result.getCurrent(), (int) result.getSize());
    }

    // ========== 详情查询 ==========

    @Override
    public WorkflowDetailDTO getById(Long id) {
        Workflow workflow = workflowMapper.selectById(id);
        if (workflow == null || workflow.getDeleted() != 0) {
            throw new BizException(ErrorCode.WORKFLOW_NOT_FOUND);
        }

        List<WorkflowNode> nodes = workflowNodeService.list(
                new LambdaQueryWrapper<WorkflowNode>()
                        .eq(WorkflowNode::getWorkflowId, id)
                        .eq(WorkflowNode::getDeleted, 0)
        );

        List<WorkflowEdge> edges = workflowEdgeService.list(
                new LambdaQueryWrapper<WorkflowEdge>()
                        .eq(WorkflowEdge::getWorkflowId, id)
                        .eq(WorkflowEdge::getDeleted, 0)
        );

        return WorkflowDetailDTO.from(workflow, nodes, edges);
    }

    // ========== 更新 ==========

    @Override
    @Transactional(rollbackFor = Exception.class)
    public WorkflowDetailDTO update(Long id, WorkflowUpdateRequest request) {
        // 1. 检查工作流存在
        Workflow workflow = workflowMapper.selectById(id);
        if (workflow == null || workflow.getDeleted() != 0) {
            throw new BizException(ErrorCode.WORKFLOW_NOT_FOUND);
        }

        // 2. 校验名称不重复（排除自身）
        if (request.name() != null && !request.name().isBlank()) {
            Long count = workflowMapper.selectCount(
                    new LambdaQueryWrapper<Workflow>()
                            .eq(Workflow::getName, request.name())
                            .ne(Workflow::getId, id)
                            .eq(Workflow::getDeleted, 0)
            );
            if (count > 0) {
                throw new BizException(ErrorCode.WORKFLOW_NAME_DUPLICATE);
            }
            workflow.setName(request.name());
        }
        if (request.description() != null) {
            workflow.setDescription(request.description());
        }
        if (request.status() != null) {
            workflow.setStatus(request.status());
        }
        workflowMapper.updateById(workflow);

        // 3. 逻辑删除原有 nodes 和 edges
        workflowNodeService.remove(
                new LambdaQueryWrapper<WorkflowNode>()
                        .eq(WorkflowNode::getWorkflowId, id)
                        .eq(WorkflowNode::getDeleted, 0)
        );
        workflowEdgeService.remove(
                new LambdaQueryWrapper<WorkflowEdge>()
                        .eq(WorkflowEdge::getWorkflowId, id)
                        .eq(WorkflowEdge::getDeleted, 0)
        );

        // 4. 批量插入新的 nodes
        List<WorkflowNode> nodes = request.nodes() != null
                ? request.nodes().stream()
                        .map(n -> {
                            WorkflowNode node = new WorkflowNode();
                            node.setWorkflowId(id);
                            node.setNodeKey(n.nodeKey());
                            node.setType(n.type());
                            node.setName(n.name() != null ? n.name() : "");
                            node.setConfig(n.config());
                            return node;
                        })
                        .toList()
                : List.of();
        if (!nodes.isEmpty()) {
            workflowNodeService.saveBatch(nodes);
        }

        // 5. 批量插入新的 edges
        List<WorkflowEdge> edges = request.edges() != null
                ? request.edges().stream()
                        .map(e -> {
                            WorkflowEdge edge = new WorkflowEdge();
                            edge.setWorkflowId(id);
                            edge.setSourceNodeKey(e.sourceNodeKey());
                            edge.setTargetNodeKey(e.targetNodeKey());
                            edge.setConditionExpr(e.conditionExpr());
                            return edge;
                        })
                        .toList()
                : List.of();
        if (!edges.isEmpty()) {
            workflowEdgeService.saveBatch(edges);
        }

        return WorkflowDetailDTO.from(workflow, nodes, edges);
    }

    // ========== 删除 ==========

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void delete(Long id) {
        Workflow workflow = workflowMapper.selectById(id);
        if (workflow == null || workflow.getDeleted() != 0) {
            throw new BizException(ErrorCode.WORKFLOW_NOT_FOUND);
        }
        workflowMapper.deleteById(id);
        // nodes 和 edges 走逻辑删除（@TableLogic）
    }
}
