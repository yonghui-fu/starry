package com.starry.workflow.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.starry.workflow.entity.WorkflowNode;
import org.apache.ibatis.annotations.Mapper;

/**
 * 工作流节点 Mapper
 */
@Mapper
public interface WorkflowNodeMapper extends BaseMapper<WorkflowNode> {
}
