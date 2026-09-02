package com.starry.workflow.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.starry.workflow.entity.Workflow;
import org.apache.ibatis.annotations.Mapper;

/**
 * 工作流 Mapper
 */
@Mapper
public interface WorkflowMapper extends BaseMapper<Workflow> {
}
