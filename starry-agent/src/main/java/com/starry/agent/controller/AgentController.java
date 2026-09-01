package com.starry.agent.controller;

import com.starry.agent.dto.AgentDetailDTO;
import com.starry.agent.entity.Agent;
import com.starry.agent.service.AgentService;
import com.starry.common.dto.PageResult;
import com.starry.common.dto.Result;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.Size;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.*;

import java.util.List;

/**
 * Agent Controller
 */
@Validated
@RestController
@RequestMapping("/api/v1/agents")
public class AgentController {

    @Autowired
    AgentService agentService;

    /**
     * 创建 Agent
     */
    @PostMapping
    public Result<Agent> create(@Valid @RequestBody AgentCreateRequest request) {
        Agent agent = request.toEntity();
        Agent created = agentService.create(agent, request.toolIds());
        return Result.ok(created);
    }

    /**
     * 分页列表查询
     */
    @GetMapping
    public Result<PageResult<Agent>> page(
            @RequestParam(defaultValue = "1") @Min(1) Integer page,
            @RequestParam(defaultValue = "20") @Min(1) @Max(100) Integer pageSize,
            @RequestParam(required = false) @Size(max = 100) String name,
            @RequestParam(required = false) @Min(0) @Max(1) Integer enabled
    ) {
        PageResult<Agent> result = agentService.page(page, pageSize, name, enabled);
        return Result.ok(result);
    }

    /**
     * 详情查询
     */
    @GetMapping("/{id}")
    public Result<AgentDetailDTO> getById(@PathVariable Long id) {
        AgentDetailDTO detail = agentService.getById(id);
        return Result.ok(detail);
    }

    /**
     * 更新 Agent 基本信息（不含工具）
     */
    @PutMapping("/{id}")
    public Result<Agent> update(@PathVariable Long id,
                                @Valid @RequestBody AgentUpdateRequest request) {
        Agent agent = request.toEntity();
        Agent updated = agentService.update(id, agent);
        return Result.ok(updated);
    }

    /**
     * 删除 Agent
     */
    @DeleteMapping("/{id}")
    public Result<Void> delete(@PathVariable Long id) {
        agentService.delete(id);
        return Result.ok();
    }

    /**
     * 全量替换工具列表
     */
    @PutMapping("/{id}/tools")
    public Result<Void> replaceTools(@PathVariable Long id,
                                     @Valid @RequestBody ReplaceToolsRequest request) {
        agentService.replaceTools(id, request.toolIds());
        return Result.ok();
    }

    /**
     * 解绑单个工具
     */
    @DeleteMapping("/{id}/tools/{toolId}")
    public Result<Void> unbindTool(@PathVariable Long id, @PathVariable Long toolId) {
        agentService.unbindTool(id, toolId);
        return Result.ok();
    }

    // ========== Request DTO ==========

    public record AgentCreateRequest(
            @Size(max = 100, message = "名称最多100字符") String name,
            @Size(max = 500, message = "描述最多500字符") String description,
            String systemPrompt,
            Long modelConfigId,
            java.math.BigDecimal temperature,
            @Min(1) Integer maxTokens,
            @Min(1) Integer maxContextTurns,
            Long knowledgeBaseId,
            Long workflowId,
            @Min(0) @Max(1) Integer enabled,
            List<Long> toolIds
    ) {
        public Agent toEntity() {
            Agent agent = new Agent();
            agent.setName(name);
            agent.setDescription(description);
            agent.setSystemPrompt(systemPrompt);
            agent.setModelConfigId(modelConfigId);
            agent.setTemperature(temperature);
            agent.setMaxTokens(maxTokens);
            agent.setMaxContextTurns(maxContextTurns);
            agent.setKnowledgeBaseId(knowledgeBaseId);
            agent.setWorkflowId(workflowId);
            agent.setEnabled(enabled);
            return agent;
        }
    }

    public record AgentUpdateRequest(
            @Size(max = 100, message = "名称最多100字符") String name,
            @Size(max = 500, message = "描述最多500字符") String description,
            String systemPrompt,
            Long modelConfigId,
            java.math.BigDecimal temperature,
            @Min(1) Integer maxTokens,
            @Min(1) Integer maxContextTurns,
            Long knowledgeBaseId,
            Long workflowId,
            @Min(0) @Max(1) Integer enabled
    ) {
        public Agent toEntity() {
            Agent agent = new Agent();
            agent.setName(name);
            agent.setDescription(description);
            agent.setSystemPrompt(systemPrompt);
            agent.setModelConfigId(modelConfigId);
            agent.setTemperature(temperature);
            agent.setMaxTokens(maxTokens);
            agent.setMaxContextTurns(maxContextTurns);
            agent.setKnowledgeBaseId(knowledgeBaseId);
            agent.setWorkflowId(workflowId);
            agent.setEnabled(enabled);
            return agent;
        }
    }

    public record ReplaceToolsRequest(
            List<Long> toolIds
    ) {
    }
}
