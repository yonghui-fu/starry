package com.starry.provider.service;

import com.starry.common.dto.PageResult;
import com.starry.provider.entity.ModelConfig;

import java.util.List;

/**
 * 模型配置 Service 接口
 */
public interface ModelConfigService {

    /**
     * 创建模型配置
     */
    ModelConfig create(ModelConfig modelConfig);

    /**
     * 分页列表查询，支持按 providerId 和 enabled 筛选
     */
    PageResult<ModelConfig> page(Integer page, Integer pageSize, Long providerId, Integer enabled);

    /**
     * 查询某提供商下的所有模型
     */
    List<ModelConfig> listByProviderId(Long providerId);

    /**
     * 详情查询
     */
    ModelConfig getById(Long id);

    /**
     * 更新模型配置
     */
    ModelConfig update(Long id, ModelConfig modelConfig);

    /**
     * 删除模型配置
     */
    void delete(Long id);

    /**
     * 批量创建模型配置（用于连通性测试时拉取模型列表）
     */
    void batchCreate(Long providerId, List<ModelConfig> modelConfigs);
}
