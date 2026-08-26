package com.starry.provider.controller;

import com.starry.common.dto.PageResult;
import com.starry.common.dto.Result;
import com.starry.provider.entity.ModelConfig;
import com.starry.provider.service.ModelConfigService;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.Size;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.Map;

/**
 * 模型配置 Controller
 */
@Validated
@RestController
@RequestMapping("/api/v1/model-configs")
public class ModelConfigController {

    @Autowired
    ModelConfigService modelConfigService;

    /**
     * 创建模型配置
     */
    @PostMapping
    public Result<ModelConfig> create(@Valid @RequestBody ModelConfigCreateRequest request) {
        ModelConfig modelConfig = request.toEntity();
        ModelConfig created = modelConfigService.create(modelConfig);
        return Result.ok(created);
    }

    /**
     * 分页列表查询
     */
    @GetMapping
    public Result<PageResult<ModelConfig>> page(
            @RequestParam(defaultValue = "1") @Min(1) Integer page,
            @RequestParam(defaultValue = "20") @Min(1) @Max(100) Integer pageSize,
            @RequestParam(required = false) Long providerId,
            @RequestParam(required = false) Integer enabled
    ) {
        PageResult<ModelConfig> result = modelConfigService.page(page, pageSize, providerId, enabled);
        return Result.ok(result);
    }

    /**
     * 查询某提供商下的所有模型
     */
    @GetMapping("/by-provider/{providerId}")
    public Result<List<ModelConfig>> listByProviderId(@PathVariable Long providerId) {
        List<ModelConfig> list = modelConfigService.listByProviderId(providerId);
        return Result.ok(list);
    }

    /**
     * 详情查询
     */
    @GetMapping("/{id}")
    public Result<ModelConfig> getById(@PathVariable Long id) {
        ModelConfig modelConfig = modelConfigService.getById(id);
        return Result.ok(modelConfig);
    }

    /**
     * 更新模型配置
     */
    @PutMapping("/{id}")
    public Result<ModelConfig> update(@PathVariable Long id,
                                      @Valid @RequestBody ModelConfigUpdateRequest request) {
        ModelConfig modelConfig = request.toEntity();
        ModelConfig updated = modelConfigService.update(id, modelConfig);
        return Result.ok(updated);
    }

    /**
     * 删除模型配置
     */
    @DeleteMapping("/{id}")
    public Result<Void> delete(@PathVariable Long id) {
        modelConfigService.delete(id);
        return Result.ok();
    }

    // ========== Request DTO ==========

    public record ModelConfigCreateRequest(
            @Min(value = 1, message = "提供商 ID 不能为空") Long providerId,
            @Size(max = 100, message = "名称最多100字符") String name,
            @Size(max = 100, message = "模型 ID 最多100字符") String modelId,
            Integer contextSize,
            Map<String, Object> extraParams,
            @Min(0) @Max(1) Integer enabled
    ) {
        public ModelConfig toEntity() {
            ModelConfig modelConfig = new ModelConfig();
            modelConfig.setProviderId(providerId);
            modelConfig.setName(name);
            modelConfig.setModelId(modelId);
            modelConfig.setContextSize(contextSize);
            modelConfig.setExtraParams(extraParams);
            modelConfig.setEnabled(enabled);
            return modelConfig;
        }
    }

    public record ModelConfigUpdateRequest(
            @Size(max = 100, message = "名称最多100字符") String name,
            @Size(max = 100, message = "模型 ID 最多100字符") String modelId,
            Integer contextSize,
            Map<String, Object> extraParams,
            @Min(0) @Max(1) Integer enabled
    ) {
        public ModelConfig toEntity() {
            ModelConfig modelConfig = new ModelConfig();
            modelConfig.setName(name);
            modelConfig.setModelId(modelId);
            modelConfig.setContextSize(contextSize);
            modelConfig.setExtraParams(extraParams);
            modelConfig.setEnabled(enabled);
            return modelConfig;
        }
    }
}
