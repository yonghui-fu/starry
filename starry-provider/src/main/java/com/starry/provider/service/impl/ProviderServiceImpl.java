package com.starry.provider.service.impl;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.starry.common.dto.PageResult;
import com.starry.common.dto.Result;
import com.starry.common.exception.BizException;
import com.starry.common.exception.ErrorCode;
import com.starry.provider.dto.ConnectionTestVO;
import com.starry.provider.dto.ProviderDetailDTO;
import com.starry.provider.dto.ProviderListDTO;
import com.starry.provider.entity.ModelConfig;
import com.starry.provider.entity.Provider;
import com.starry.provider.entity.ProviderHealth;
import com.starry.provider.mapper.ModelConfigMapper;
import com.starry.provider.mapper.ProviderHealthMapper;
import com.starry.provider.mapper.ProviderMapper;
import com.starry.provider.adapter.ProviderAdapterFactory;
import com.starry.provider.service.ModelConfigService;
import com.starry.provider.util.AuthConfigMasker;
import com.starry.provider.service.ProviderService;
import okhttp3.OkHttpClient;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.cache.annotation.CacheEvict;
import org.springframework.cache.annotation.Cacheable;
import org.springframework.cache.annotation.Caching;
import org.springframework.stereotype.Service;

import java.util.List;
import java.util.concurrent.TimeUnit;

/**
 * 模型提供商 Service 实现
 */
@Service
public class ProviderServiceImpl implements ProviderService {

    @Autowired
    ProviderMapper providerMapper;
    @Autowired
    ModelConfigMapper modelConfigMapper;
    @Autowired
    ProviderHealthMapper providerHealthMapper;
    @Autowired
    ProviderAdapterFactory providerAdapterFactory;
    @Autowired
    ModelConfigService modelConfigService;

    private final OkHttpClient shortTimeoutClient = new OkHttpClient.Builder()
            .connectTimeout(5, TimeUnit.SECONDS)
            .readTimeout(10, TimeUnit.SECONDS)
            .build();

    @Override
    @CacheEvict(cacheNames = "provider-cache", allEntries = true)
    public Provider create(Provider provider) {
        // 校验名称不重复
        Long count = providerMapper.selectCount(
                new LambdaQueryWrapper<Provider>()
                        .eq(Provider::getName, provider.getName())
                        .eq(Provider::getDeleted, 0)
        );
        if (count > 0) {
            throw new BizException(ErrorCode.PROVIDER_NAME_DUPLICATE);
        }
        providerMapper.insert(provider);
        return provider;
    }

    @Override
    @Cacheable(cacheNames = "provider-cache", key = "'list:' + #page + ':' + #pageSize + ':' + #type + ':' + #enabled")
    public PageResult<ProviderListDTO> page(Integer page, Integer pageSize, String type, Integer enabled) {
        LambdaQueryWrapper<Provider> wrapper = new LambdaQueryWrapper<>();
        if (type != null && !type.isEmpty()) {
            wrapper.eq(Provider::getType, type);
        }
        if (enabled != null) {
            wrapper.eq(Provider::getEnabled, enabled);
        }
        wrapper.eq(Provider::getDeleted, 0);
        wrapper.orderByDesc(Provider::getCreatedAt);

        Page<Provider> p = new Page<>(page, pageSize);
        Page<Provider> result = providerMapper.selectPage(p, wrapper);

        // 组装 ProviderListDTO，填充模型数、模型列表和健康状态
        List<ProviderListDTO> dtoList = result.getRecords().stream().map(provider -> {
            // 查询该 provider 下的模型列表
            List<ModelConfig> modelList = modelConfigMapper.selectList(
                    new LambdaQueryWrapper<ModelConfig>()
                            .eq(ModelConfig::getProviderId, provider.getId())
                            .eq(ModelConfig::getDeleted, 0)
                            .orderByDesc(ModelConfig::getCreatedAt)
            );
            int modelCount = modelList.size();
            // 查询健康状态
            ProviderHealth health = providerHealthMapper.selectOne(
                    new LambdaQueryWrapper<ProviderHealth>()
                            .eq(ProviderHealth::getProviderId, provider.getId())
            );
            String healthStatus = health != null ? health.getStatus() : "UNKNOWN";
            provider.setAuthConfig(AuthConfigMasker.mask(provider.getAuthConfig()));
            return new ProviderListDTO(provider, modelCount, healthStatus, modelList);
        }).toList();

        return PageResult.of(
                dtoList,
                result.getTotal(),
                (int) result.getCurrent(),
                (int) result.getSize()
        );
    }

    @Override
    @Cacheable(cacheNames = "provider-cache", key = "'detail:' + #id")
    public ProviderDetailDTO getById(Long id) {
        Provider provider = providerMapper.selectById(id);
        if (provider == null || provider.getDeleted() != 0) {
            throw new BizException(ErrorCode.PROVIDER_NOT_FOUND);
        }

        // 查询关联的模型配置列表
        List<ModelConfig> modelConfigs = modelConfigMapper.selectList(
                new LambdaQueryWrapper<ModelConfig>()
                        .eq(ModelConfig::getProviderId, id)
                        .eq(ModelConfig::getDeleted, 0)
                        .orderByDesc(ModelConfig::getCreatedAt)
        );

        // 查询健康状态
        ProviderHealth health = providerHealthMapper.selectOne(
                new LambdaQueryWrapper<ProviderHealth>()
                        .eq(ProviderHealth::getProviderId, id)
        );

        provider.setAuthConfig(AuthConfigMasker.mask(provider.getAuthConfig()));
        return new ProviderDetailDTO(provider, modelConfigs, health);
    }

    @Override
    @CacheEvict(cacheNames = "provider-cache", allEntries = true)
    public Provider update(Long id, Provider provider) {
        Provider existing = providerMapper.selectById(id);
        if (existing == null || existing.getDeleted() != 0) {
            throw new BizException(ErrorCode.PROVIDER_NOT_FOUND);
        }

        // 校验名称不重复（排除自身）
        Long count = providerMapper.selectCount(
                new LambdaQueryWrapper<Provider>()
                        .eq(Provider::getName, provider.getName())
                        .ne(Provider::getId, id)
                        .eq(Provider::getDeleted, 0)
        );
        if (count > 0) {
            throw new BizException(ErrorCode.PROVIDER_NAME_DUPLICATE);
        }

        provider.setId(id);
        providerMapper.updateById(provider);
        return providerMapper.selectById(id);
    }

    @Override
    @CacheEvict(cacheNames = "provider-cache", allEntries = true)
    public void delete(Long id) {
        Provider existing = providerMapper.selectById(id);
        if (existing == null || existing.getDeleted() != 0) {
            throw new BizException(ErrorCode.PROVIDER_NOT_FOUND);
        }
        providerMapper.deleteById(id);
    }

    @Override
    public Result<ConnectionTestVO> testConnection(Long id) {
        // 直接从 DB 取原始 Provider（不走 getById，避免被 authConfig 打码，
        // 否则 adapter 会拿到 *** 形式的 key，鉴权失败）
        Provider provider = providerMapper.selectById(id);
        if (provider == null || provider.getDeleted() != 0) {
            throw new BizException(ErrorCode.PROVIDER_NOT_FOUND);
        }
        ConnectionTestVO vo = testConnection(provider).getData();
        // 连通性测试成功后，自动保存模型列表
        if (vo != null && vo.success() && vo.modelList() != null && !vo.modelList().isEmpty()) {
            try {
                modelConfigService.batchCreate(id, vo.modelList());
            } catch (Exception e) {
                // 同步失败不影响连接测试结果，仅记录日志
            }
        }
        return vo.success()
                ? Result.ok(vo)
                : Result.fail(vo != null ? vo.errorMessage() : "unknown error");
    }

    @Override
    public Result<ConnectionTestVO> testConnection(Provider provider) {
        ConnectionTestVO vo = providerAdapterFactory.testConnection(provider, shortTimeoutClient);
        return vo.success()
                ? Result.ok(vo)
                : Result.fail(vo.errorMessage());
    }
}
