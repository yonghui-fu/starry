package com.starry.provider.service.impl;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.starry.common.dto.PageResult;
import com.starry.common.exception.BizException;
import com.starry.common.exception.ErrorCode;
import com.starry.provider.entity.ModelConfig;
import com.starry.provider.entity.Provider;
import com.starry.provider.mapper.ModelConfigMapper;
import com.starry.provider.mapper.ProviderMapper;
import com.starry.provider.service.ModelConfigService;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.cache.annotation.CacheEvict;
import org.springframework.cache.annotation.Cacheable;
import org.springframework.stereotype.Service;

import java.util.List;

/**
 * 模型配置 Service 实现
 */
@Service
public class ModelConfigServiceImpl implements ModelConfigService {

    @Autowired
    ModelConfigMapper modelConfigMapper;
    @Autowired
    ProviderMapper providerMapper;

    @Override
    @CacheEvict(cacheNames = "provider-cache", allEntries = true)
    public ModelConfig create(ModelConfig modelConfig) {
        // 校验提供商存在
        Provider provider = providerMapper.selectById(modelConfig.getProviderId());
        if (provider == null || provider.getDeleted() != 0) {
            throw new BizException(ErrorCode.PROVIDER_NOT_FOUND);
        }
        // 校验模型名称不重复（同 provider 下）
        Long nameCount = modelConfigMapper.selectCount(
                new LambdaQueryWrapper<ModelConfig>()
                        .eq(ModelConfig::getProviderId, modelConfig.getProviderId())
                        .eq(ModelConfig::getName, modelConfig.getName())
                        .eq(ModelConfig::getDeleted, 0)
        );
        if (nameCount > 0) {
            throw new BizException(ErrorCode.MODEL_CONFIG_NAME_DUPLICATE);
        }
        // 校验模型 ID 不重复（同 provider 下）
        Long modelIdCount = modelConfigMapper.selectCount(
                new LambdaQueryWrapper<ModelConfig>()
                        .eq(ModelConfig::getProviderId, modelConfig.getProviderId())
                        .eq(ModelConfig::getModelId, modelConfig.getModelId())
                        .eq(ModelConfig::getDeleted, 0)
        );
        if (modelIdCount > 0) {
            throw new BizException(ErrorCode.MODEL_CONFIG_MODEL_ID_DUPLICATE);
        }
        modelConfigMapper.insert(modelConfig);
        return modelConfig;
    }

    @Override
    @Cacheable(cacheNames = "provider-cache", key = "'model-config-list:' + #page + ':' + #pageSize + ':' + #providerId + ':' + #enabled")
    public PageResult<ModelConfig> page(Integer page, Integer pageSize, Long providerId, Integer enabled) {
        LambdaQueryWrapper<ModelConfig> wrapper = new LambdaQueryWrapper<>();
        if (providerId != null) {
            wrapper.eq(ModelConfig::getProviderId, providerId);
        }
        if (enabled != null) {
            wrapper.eq(ModelConfig::getEnabled, enabled);
        }
        wrapper.eq(ModelConfig::getDeleted, 0);
        wrapper.orderByDesc(ModelConfig::getCreatedAt);

        Page<ModelConfig> p = new Page<>(page, pageSize);
        Page<ModelConfig> result = modelConfigMapper.selectPage(p, wrapper);
        return PageResult.of(
                result.getRecords(),
                result.getTotal(),
                (int) result.getCurrent(),
                (int) result.getSize()
        );
    }

    @Override
    public List<ModelConfig> listByProviderId(Long providerId) {
        return modelConfigMapper.selectList(
                new LambdaQueryWrapper<ModelConfig>()
                        .eq(ModelConfig::getProviderId, providerId)
                        .eq(ModelConfig::getDeleted, 0)
                        .orderByDesc(ModelConfig::getCreatedAt)
        );
    }

    @Override
    public ModelConfig getById(Long id) {
        ModelConfig modelConfig = modelConfigMapper.selectById(id);
        if (modelConfig == null || modelConfig.getDeleted() != 0) {
            throw new BizException(ErrorCode.MODEL_CONFIG_NOT_FOUND);
        }
        return modelConfig;
    }

    @Override
    @CacheEvict(cacheNames = "provider-cache", allEntries = true)
    public ModelConfig update(Long id, ModelConfig modelConfig) {
        ModelConfig existing = modelConfigMapper.selectById(id);
        if (existing == null || existing.getDeleted() != 0) {
            throw new BizException(ErrorCode.MODEL_CONFIG_NOT_FOUND);
        }
        // 校验名称不重复（同 provider 下，排除自身）
        Long nameCount = modelConfigMapper.selectCount(
                new LambdaQueryWrapper<ModelConfig>()
                        .eq(ModelConfig::getProviderId, existing.getProviderId())
                        .eq(ModelConfig::getName, modelConfig.getName())
                        .ne(ModelConfig::getId, id)
                        .eq(ModelConfig::getDeleted, 0)
        );
        if (nameCount > 0) {
            throw new BizException(ErrorCode.MODEL_CONFIG_NAME_DUPLICATE);
        }
        // 校验模型 ID 不重复（同 provider 下，排除自身）
        Long modelIdCount = modelConfigMapper.selectCount(
                new LambdaQueryWrapper<ModelConfig>()
                        .eq(ModelConfig::getProviderId, existing.getProviderId())
                        .eq(ModelConfig::getModelId, modelConfig.getModelId())
                        .ne(ModelConfig::getId, id)
                        .eq(ModelConfig::getDeleted, 0)
        );
        if (modelIdCount > 0) {
            throw new BizException(ErrorCode.MODEL_CONFIG_MODEL_ID_DUPLICATE);
        }
        modelConfig.setId(id);
        modelConfig.setProviderId(existing.getProviderId());
        modelConfigMapper.updateById(modelConfig);
        return modelConfigMapper.selectById(id);
    }

    @Override
    @CacheEvict(cacheNames = "provider-cache", allEntries = true)
    public void delete(Long id) {
        ModelConfig existing = modelConfigMapper.selectById(id);
        if (existing == null || existing.getDeleted() != 0) {
            throw new BizException(ErrorCode.MODEL_CONFIG_NOT_FOUND);
        }
        modelConfigMapper.deleteById(id);
    }

    @Override
    @CacheEvict(cacheNames = "provider-cache", allEntries = true)
    public void batchCreate(Long providerId, List<ModelConfig> modelConfigs) {
        // 校验提供商存在且启用
        Provider provider = providerMapper.selectById(providerId);
        if (provider == null || provider.getDeleted() != 0) {
            throw new BizException(ErrorCode.PROVIDER_NOT_FOUND);
        }
        if (provider.getEnabled() != 1) {
            throw new BizException(ErrorCode.PROVIDER_NOT_ENABLED);
        }
        for (ModelConfig modelConfig : modelConfigs) {
            modelConfig.setProviderId(providerId);
            // 避免重复（根据 modelId 判断）
            Long modelIdCount = modelConfigMapper.selectCount(
                    new LambdaQueryWrapper<ModelConfig>()
                            .eq(ModelConfig::getProviderId, providerId)
                            .eq(ModelConfig::getModelId, modelConfig.getModelId())
                            .eq(ModelConfig::getDeleted, 0)
            );
            if (modelIdCount == 0) {
                modelConfigMapper.insert(modelConfig);
            }
        }
    }
}
