package com.starry.agent.service;

import com.starry.agent.dto.AgentDetailDTO;
import com.starry.agent.entity.Agent;
import com.starry.common.dto.PageResult;

import java.util.List;

/**
 * Agent Service 接口
 */
public interface AgentService {

    /**
     * 创建 Agent（可选绑定工具）
     */
    Agent create(Agent agent, List<Long> toolIds);

    /**
     * 分页列表查询，支持按 name 和 enabled 筛选
     */
    PageResult<Agent> page(Integer page, Integer pageSize, String name, Integer enabled);

    /**
     * 详情查询，返回 Agent 及关联的工具列表（@Cacheable）
     */
    AgentDetailDTO getById(Long id);

    /**
     * 更新 Agent 基本信息（不含工具）
     */
    Agent update(Long id, Agent agent);

    /**
     * 删除 Agent（逻辑删除 + 级联物理删除 agent_tool）
     */
    void delete(Long id);

    /**
     * 全量替换工具列表
     */
    void replaceTools(Long agentId, List<Long> toolIds);

    /**
     * 解绑单个工具
     */
    void unbindTool(Long agentId, Long toolId);
}
