package com.starry.provider.controller;

import com.starry.common.dto.PageResult;
import com.starry.common.dto.Result;
import com.starry.provider.dto.ConnectionTestVO;
import com.starry.provider.dto.ProviderDetailDTO;
import com.starry.provider.dto.ProviderListDTO;
import com.starry.provider.entity.Provider;
import com.starry.provider.service.ProviderService;
import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.Size;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.*;

import java.util.Map;

/**
 * 模型提供商 Controller
 */
@Validated
@RestController
@RequestMapping("/api/v1/providers")
public class ProviderController {

    @Autowired
    ProviderService providerService;

    /**
     * 创建提供商
     */
    @PostMapping
    public Result<Provider> create(@Valid @RequestBody ProviderCreateRequest request) {
        Provider provider = request.toEntity();
        Provider created = providerService.create(provider);
        return Result.ok(created);
    }

    /**
     * 分页列表查询
     */
    @GetMapping
    public Result<PageResult<ProviderListDTO>> page(
            @RequestParam(defaultValue = "1") @Min(1) Integer page,
            @RequestParam(defaultValue = "20") @Min(1) @Max(100) Integer pageSize,
            @RequestParam(required = false) @Size(max = 30) String type,
            @RequestParam(required = false) Integer enabled
    ) {
        PageResult<ProviderListDTO> result = providerService.page(page, pageSize, type, enabled);
        return Result.ok(result);
    }

    /**
     * 详情查询
     */
    @GetMapping("/{id}")
    public Result<ProviderDetailDTO> getById(@PathVariable Long id) {
        ProviderDetailDTO detail = providerService.getById(id);
        return Result.ok(detail);
    }

    /**
     * 更新提供商
     */
    @PutMapping("/{id}")
    public Result<Provider> update(@PathVariable Long id,
                                   @Valid @RequestBody ProviderUpdateRequest request) {
        Provider provider = request.toEntity();
        Provider updated = providerService.update(id, provider);
        return Result.ok(updated);
    }

    /**
     * 删除提供商
     */
    @DeleteMapping("/{id}")
    public Result<Void> delete(@PathVariable Long id) {
        providerService.delete(id);
        return Result.ok();
    }

    /**
     * 连通性测试
     */
    @PostMapping("/{id}/test-connection")
    public Result<ConnectionTestVO> testConnection(@PathVariable Long id) {
        return providerService.testConnection(id);
    }

    // ========== Request DTO ==========

    public record ProviderCreateRequest(
            @Size(max = 100, message = "名称最多100字符") String name,
            @Size(max = 30, message = "类型最多30字符") String type,
            @Size(max = 500, message = "baseUrl最多500字符") String baseUrl,
            Map<String, Object> authConfig,
            @Min(0) @Max(1) Integer enabled
    ) {
        public Provider toEntity() {
            Provider provider = new Provider();
            provider.setName(name);
            provider.setType(type);
            provider.setBaseUrl(baseUrl);
            provider.setAuthConfig(authConfig);
            provider.setEnabled(enabled);
            return provider;
        }
    }

    @JsonIgnoreProperties(ignoreUnknown = true)
    public record ProviderUpdateRequest(
            @Size(max = 100, message = "名称最多100字符") String name,
            @Size(max = 30, message = "类型最多30字符") String type,
            @Size(max = 500, message = "baseUrl最多500字符") String baseUrl,
            Map<String, Object> authConfig,
            @Min(0) @Max(1) Integer enabled
    ) {
        public Provider toEntity() {
            Provider provider = new Provider();
            provider.setName(name);
            provider.setType(type);
            provider.setBaseUrl(baseUrl);
            provider.setAuthConfig(authConfig);
            provider.setEnabled(enabled);
            return provider;
        }
    }
}
