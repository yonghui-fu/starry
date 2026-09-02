package com.starry.workflow.service.impl;

import com.baomidou.mybatisplus.extension.service.impl.ServiceImpl;
import com.starry.workflow.entity.WorkflowEdge;
import com.starry.workflow.mapper.WorkflowEdgeMapper;
import com.starry.workflow.service.WorkflowEdgeService;
import org.springframework.stereotype.Service;

/**
 * 工作流连线 Service 实现
 */
@Service
public class WorkflowEdgeServiceImpl extends ServiceImpl<WorkflowEdgeMapper, WorkflowEdge> implements WorkflowEdgeService {
}
