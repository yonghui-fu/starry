package com.starry.workflow.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.starry.workflow.entity.WorkflowRun;
import org.apache.ibatis.annotations.Mapper;

/**
 * 工作流执行记录 Mapper
 */
@Mapper
public interface WorkflowRunMapper extends BaseMapper<WorkflowRun> {
}
