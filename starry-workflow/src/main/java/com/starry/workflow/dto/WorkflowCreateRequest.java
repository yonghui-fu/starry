package com.starry.workflow.dto;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.Size;

import java.util.List;

/**
 * 创建工作流请求
 */
@JsonIgnoreProperties(ignoreUnknown = true)
public record WorkflowCreateRequest(
        @NotBlank(message = "名称不能为空") @Size(max = 100, message = "名称最多100字符") String name,
        @Size(max = 500, message = "描述最多500字符") String description,
        @Size(max = 20, message = "状态最多20字符") String status,
        @NotEmpty(message = "节点列表不能为空") @Valid List<NodeRequest> nodes,
        @Valid List<EdgeRequest> edges
) {

    /**
     * 节点请求
     */
    @JsonIgnoreProperties(ignoreUnknown = true)
    public record NodeRequest(
            @NotBlank(message = "nodeKey 不能为空") @Size(max = 100) String nodeKey,
            @NotBlank(message = "type 不能为空") @Size(max = 50) String type,
            @Size(max = 100) String name,
            Object config
    ) {}

    /**
     * 边请求
     */
    @JsonIgnoreProperties(ignoreUnknown = true)
    public record EdgeRequest(
            @NotBlank(message = "sourceNodeKey 不能为空") @Size(max = 100) String sourceNodeKey,
            @NotBlank(message = "targetNodeKey 不能为空") @Size(max = 100) String targetNodeKey,
            @Size(max = 500) String conditionExpr
    ) {}
}
