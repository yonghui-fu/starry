package com.starry.workflow.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.starry.workflow.entity.WorkflowNodeRun;
import org.apache.ibatis.annotations.Mapper;

/**
 * 工作流节点执行记录 Mapper
 */
@Mapper
public interface WorkflowNodeRunMapper extends BaseMapper<WorkflowNodeRun> {
}
