package com.starry.workflow.controller;

import com.starry.common.dto.PageResult;
import com.starry.common.dto.Result;
import com.starry.workflow.dto.WorkflowCreateRequest;
import com.starry.workflow.dto.WorkflowDetailDTO;
import com.starry.workflow.dto.WorkflowListDTO;
import com.starry.workflow.dto.WorkflowUpdateRequest;
import com.starry.workflow.service.WorkflowService;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.Size;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.*;

/**
 * 工作流 Controller
 */
@Validated
@RestController
@RequestMapping("/api/v1/workflows")
public class WorkflowController {

    @Autowired
    WorkflowService workflowService;

    /**
     * 创建工作流
     */
    @PostMapping
    public Result<WorkflowDetailDTO> create(@Valid @RequestBody WorkflowCreateRequest request) {
        WorkflowDetailDTO detail = workflowService.create(request);
        return Result.ok(detail);
    }

    /**
     * 分页查询工作流列表
     */
    @GetMapping
    public Result<PageResult<WorkflowListDTO>> page(
            @RequestParam(defaultValue = "1") @Min(1) Integer page,
            @RequestParam(defaultValue = "20") @Min(1) @Max(100) Integer pageSize,
            @RequestParam(required = false) @Size(max = 100) String name,
            @RequestParam(required = false) @Size(max = 20) String status
    ) {
        PageResult<WorkflowListDTO> result = workflowService.page(page, pageSize, name, status);
        return Result.ok(result);
    }

    /**
     * 查询工作流详情（含完整节点和边）
     */
    @GetMapping("/{id}")
    public Result<WorkflowDetailDTO> getById(@PathVariable Long id) {
        WorkflowDetailDTO detail = workflowService.getById(id);
        return Result.ok(detail);
    }

    /**
     * 更新工作流
     */
    @PutMapping("/{id}")
    public Result<WorkflowDetailDTO> update(@PathVariable Long id,
                                            @Valid @RequestBody WorkflowUpdateRequest request) {
        WorkflowDetailDTO detail = workflowService.update(id, request);
        return Result.ok(detail);
    }

    /**
     * 删除工作流（逻辑删除）
     */
    @DeleteMapping("/{id}")
    public Result<Void> delete(@PathVariable Long id) {
        workflowService.delete(id);
        return Result.ok();
    }
}
