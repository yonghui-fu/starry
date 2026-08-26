package com.starry.agent.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.time.LocalDateTime;

/**
 * Agent 与工具关联实体
 */
@Data
@TableName(value = "agent_tool")
public class AgentTool {

    /**
     * 主键，自增
     */
    @TableId(type = IdType.AUTO)
    private Long id;

    /**
     * Agent ID
     */
    private Long agentId;

    /**
     * 工具 ID（关联 mcp_server.id）
     */
    private Long toolId;

    /**
     * 创建时间
     */
    private LocalDateTime createdAt;
}
