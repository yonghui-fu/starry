package com.starry.agent.service.impl;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.starry.agent.dto.AgentDetailDTO;
import com.starry.agent.entity.Agent;
import com.starry.agent.entity.AgentTool;
import com.starry.agent.mapper.AgentMapper;
import com.starry.agent.mapper.AgentToolMapper;
import com.starry.agent.service.AgentService;
import com.starry.common.dto.PageResult;
import com.starry.common.exception.BizException;
import com.starry.common.exception.ErrorCode;
import com.starry.mcp.entity.McpTool;
import com.starry.mcp.service.McpToolService;
import com.starry.provider.entity.ModelConfig;
import com.starry.provider.mapper.ModelConfigMapper;
import com.starry.workflow.entity.Workflow;
import com.starry.workflow.mapper.WorkflowMapper;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.cache.annotation.CacheEvict;
import org.springframework.cache.annotation.Cacheable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

/**
 * Agent Service 实现
 */
@Service
public class AgentServiceImpl implements AgentService {

    @Autowired
    AgentMapper agentMapper;
    @Autowired
    AgentToolMapper agentToolMapper;
    @Autowired
    ModelConfigMapper modelConfigMapper;
    @Autowired
    WorkflowMapper workflowMapper;
    @Autowired
    McpToolService mcpToolService;

    /**
     * 单个 Agent 最多绑定工具数（防止 tools 参数过长影响 LLM 效果）
     */
    @Value("${agent.max-tool-count:10}")
    int maxToolCount;

    @Override
    @Transactional
    @CacheEvict(cacheNames = "agent-cache", allEntries = true)
    public Agent create(Agent agent, List<Long> toolIds) {
        // 校验名称不重复
        checkNameDuplicate(agent.getName(), null);

        // 校验模型配置存在
        checkModelConfigExists(agent.getModelConfigId());

        // 校验工作流存在（可选）
        checkWorkflowExists(agent.getWorkflowId());

        agentMapper.insert(agent);

        // 绑定工具
        if (toolIds != null && !toolIds.isEmpty()) {
            validateAndBindTools(agent.getId(), toolIds);
        }

        return agent;
    }

    @Override
    public PageResult<Agent> page(Integer page, Integer pageSize, String name, Integer enabled) {
        LambdaQueryWrapper<Agent> wrapper = new LambdaQueryWrapper<>();
        if (name != null && !name.isEmpty()) {
            wrapper.like(Agent::getName, name);
        }
        if (enabled != null) {
            wrapper.eq(Agent::getEnabled, enabled);
        }
        wrapper.eq(Agent::getDeleted, 0);
        wrapper.orderByDesc(Agent::getCreatedAt);

        Page<Agent> p = new Page<>(page, pageSize);
        Page<Agent> result = agentMapper.selectPage(p, wrapper);
        return PageResult.of(
                result.getRecords(),
                result.getTotal(),
                (int) result.getCurrent(),
                (int) result.getSize()
        );
    }

    @Override
    @Cacheable(cacheNames = "agent-cache", key = "'detail:' + #id")
    public AgentDetailDTO getById(Long id) {
        Agent agent = agentMapper.selectById(id);
        if (agent == null || agent.getDeleted() != 0) {
            throw new BizException(ErrorCode.AGENT_NOT_FOUND);
        }

        // 查询关联的工具列表
        List<AgentTool> agentTools = agentToolMapper.selectList(
                new LambdaQueryWrapper<AgentTool>()
                        .eq(AgentTool::getAgentId, id)
        );

        List<Long> toolIds = agentTools.stream()
                .map(AgentTool::getToolId)
                .collect(Collectors.toList());

        // 查询工具详情（跨模块走 MCP 的 Service 接口）
        List<AgentDetailDTO.AgentToolVO> tools = new ArrayList<>();
        if (!toolIds.isEmpty()) {
            Map<Long, McpTool> toolMap = mcpToolService.listByIds(toolIds).stream()
                    .collect(Collectors.toMap(McpTool::getId, t -> t));
            for (Long toolId : toolIds) {
                McpTool tool = toolMap.get(toolId);
                if (tool == null) {
                    // 工具已被 Server 下线，跳过
                    continue;
                }
                AgentDetailDTO.AgentToolVO vo = new AgentDetailDTO.AgentToolVO();
                vo.setId(toolId);
                vo.setName(tool.getName());
                vo.setType("mcp");
                tools.add(vo);
            }
        }

        return new AgentDetailDTO(agent, tools);
    }

    @Override
    @CacheEvict(cacheNames = "agent-cache", allEntries = true)
    public Agent update(Long id, Agent agent) {
        Agent existing = agentMapper.selectById(id);
        if (existing == null || existing.getDeleted() != 0) {
            throw new BizException(ErrorCode.AGENT_NOT_FOUND);
        }

        // 校验名称不重复（排除自身）
        checkNameDuplicate(agent.getName(), id);

        // 校验模型配置存在
        checkModelConfigExists(agent.getModelConfigId());

        // 校验工作流存在（可选）
        checkWorkflowExists(agent.getWorkflowId());

        agent.setId(id);
        LambdaUpdateWrapper<Agent> wrapper = new LambdaUpdateWrapper<Agent>()
                .eq(Agent::getId, id);
        // updateById 默认忽略 null 字段，可空绑定字段为 null 时需显式 set，否则无法解除知识库/工作流绑定
        if (agent.getWorkflowId() == null) {
            wrapper.set(Agent::getWorkflowId, null);
        }
        if (agent.getKnowledgeBaseId() == null) {
            wrapper.set(Agent::getKnowledgeBaseId, null);
        }
        agentMapper.update(agent, wrapper);
        return agentMapper.selectById(id);
    }

    @Override
    @Transactional
    @CacheEvict(cacheNames = "agent-cache", allEntries = true)
    public void delete(Long id) {
        Agent existing = agentMapper.selectById(id);
        if (existing == null || existing.getDeleted() != 0) {
            throw new BizException(ErrorCode.AGENT_NOT_FOUND);
        }

        // 逻辑删除 Agent
        agentMapper.deleteById(id);

        // 级联物理删除 agent_tool
        agentToolMapper.delete(
                new LambdaQueryWrapper<AgentTool>()
                        .eq(AgentTool::getAgentId, id)
        );
    }

    @Override
    @Transactional
    @CacheEvict(cacheNames = "agent-cache", allEntries = true)
    public void replaceTools(Long agentId, List<Long> toolIds) {
        Agent existing = agentMapper.selectById(agentId);
        if (existing == null || existing.getDeleted() != 0) {
            throw new BizException(ErrorCode.AGENT_NOT_FOUND);
        }

        // 删除原有工具关联
        agentToolMapper.delete(
                new LambdaQueryWrapper<AgentTool>()
                        .eq(AgentTool::getAgentId, agentId)
        );

        // 插入新工具关联
        if (toolIds != null && !toolIds.isEmpty()) {
            validateAndBindTools(agentId, toolIds);
        }
    }

    @Override
    @Transactional
    @CacheEvict(cacheNames = "agent-cache", allEntries = true)
    public void unbindTool(Long agentId, Long toolId) {
        Agent existing = agentMapper.selectById(agentId);
        if (existing == null || existing.getDeleted() != 0) {
            throw new BizException(ErrorCode.AGENT_NOT_FOUND);
        }

        agentToolMapper.delete(
                new LambdaQueryWrapper<AgentTool>()
                        .eq(AgentTool::getAgentId, agentId)
                        .eq(AgentTool::getToolId, toolId)
        );
    }

    private void checkNameDuplicate(String name, Long excludeId) {
        LambdaQueryWrapper<Agent> wrapper = new LambdaQueryWrapper<Agent>()
                .eq(Agent::getName, name)
                .eq(Agent::getDeleted, 0);
        if (excludeId != null) {
            wrapper.ne(Agent::getId, excludeId);
        }
        Long count = agentMapper.selectCount(wrapper);
        if (count > 0) {
            throw new BizException(ErrorCode.AGENT_NAME_DUPLICATE);
        }
    }

    private void checkModelConfigExists(Long modelConfigId) {
        ModelConfig modelConfig = modelConfigMapper.selectById(modelConfigId);
        if (modelConfig == null || modelConfig.getDeleted() != 0) {
            throw new BizException(ErrorCode.AGENT_MODEL_CONFIG_NOT_FOUND);
        }
    }

    private void checkWorkflowExists(Long workflowId) {
        if (workflowId == null) {
            return;
        }
        Workflow workflow = workflowMapper.selectById(workflowId);
        if (workflow == null || workflow.getDeleted() != 0) {
            throw new BizException(ErrorCode.WORKFLOW_NOT_FOUND);
        }
    }

    /**
     * 绑定前校验：去重、数量上限、工具存在且所属 MCP Server 启用
     */
    private void validateAndBindTools(Long agentId, List<Long> toolIds) {
        List<Long> distinctIds = toolIds.stream().distinct().toList();
        if (distinctIds.size() > maxToolCount) {
            throw new BizException(ErrorCode.AGENT_TOOL_LIMIT_EXCEEDED,
                    "每个 Agent 最多绑定 " + maxToolCount + " 个工具");
        }
        mcpToolService.checkToolsAvailable(distinctIds);
        bindTools(agentId, distinctIds);
    }

    private void bindTools(Long agentId, List<Long> toolIds) {
        LocalDateTime now = LocalDateTime.now();
        for (Long toolId : toolIds) {
            // 检查是否已存在
            Long count = agentToolMapper.selectCount(
                    new LambdaQueryWrapper<AgentTool>()
                            .eq(AgentTool::getAgentId, agentId)
                            .eq(AgentTool::getToolId, toolId)
            );
            if (count > 0) {
                throw new BizException(ErrorCode.AGENT_TOOL_DUPLICATE);
            }

            AgentTool agentTool = new AgentTool();
            agentTool.setAgentId(agentId);
            agentTool.setToolId(toolId);
            agentTool.setCreatedAt(now);
            agentToolMapper.insert(agentTool);
        }
    }
}
