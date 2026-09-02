package com.starry.workflow.service.impl;

import com.baomidou.mybatisplus.extension.service.impl.ServiceImpl;
import com.starry.workflow.entity.WorkflowNode;
import com.starry.workflow.mapper.WorkflowNodeMapper;
import com.starry.workflow.service.WorkflowNodeService;
import org.springframework.stereotype.Service;

/**
 * 工作流节点 Service 实现
 */
@Service
public class WorkflowNodeServiceImpl extends ServiceImpl<WorkflowNodeMapper, WorkflowNode> implements WorkflowNodeService {
}
