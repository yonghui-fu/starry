package com.starry.workflow.dto;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Size;

import java.util.List;

/**
 * 更新工作流请求
 */
@JsonIgnoreProperties(ignoreUnknown = true)
public record WorkflowUpdateRequest(
        @Size(max = 100, message = "名称最多100字符") String name,
        @Size(max = 500, message = "描述最多500字符") String description,
        @Size(max = 20, message = "状态最多20字符") String status,
        @Valid List<WorkflowCreateRequest.NodeRequest> nodes,
        @Valid List<WorkflowCreateRequest.EdgeRequest> edges
) {}
