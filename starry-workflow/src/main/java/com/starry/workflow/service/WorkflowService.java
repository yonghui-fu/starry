package com.starry.workflow.service;

import com.starry.common.dto.PageResult;
import com.starry.workflow.dto.WorkflowCreateRequest;
import com.starry.workflow.dto.WorkflowDetailDTO;
import com.starry.workflow.dto.WorkflowListDTO;
import com.starry.workflow.dto.WorkflowUpdateRequest;

/**
 * 工作流 Service 接口
 */
public interface WorkflowService {

    /**
     * 创建工作流，同时写入 nodes 和 edges
     */
    WorkflowDetailDTO create(WorkflowCreateRequest request);

    /**
     * 分页查询工作流列表
     */
    PageResult<WorkflowListDTO> page(Integer page, Integer pageSize, String name, String status);

    /**
     * 查询工作流详情（含完整节点和边）
     */
    WorkflowDetailDTO getById(Long id);

    /**
     * 更新工作流（替换 nodes 和 edges）
     */
    WorkflowDetailDTO update(Long id, WorkflowUpdateRequest request);

    /**
     * 逻辑删除工作流（同时删除 nodes 和 edges）
     */
    void delete(Long id);
}
