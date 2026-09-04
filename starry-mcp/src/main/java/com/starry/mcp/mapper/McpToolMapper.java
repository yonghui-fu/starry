package com.starry.mcp.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.starry.mcp.entity.McpTool;
import org.apache.ibatis.annotations.Delete;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

import java.util.List;

/**
 * MCP 工具 Mapper
 */
@Mapper
public interface McpToolMapper extends BaseMapper<McpTool> {

    /**
     * 物理删除指定工具（同步 tools/list 时移除远端已下线的工具，不走逻辑删除）
     */
    @Delete("<script>DELETE FROM mcp_tool WHERE id IN " +
            "<foreach collection='ids' item='id' open='(' separator=',' close=')'>#{id}</foreach></script>")
    int deleteByIdsPhysical(@Param("ids") List<Long> ids);
}
