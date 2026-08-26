package com.starry.provider.service;

import com.starry.common.dto.PageResult;
import com.starry.common.dto.Result;
import com.starry.provider.dto.ConnectionTestVO;
import com.starry.provider.dto.ProviderDetailDTO;
import com.starry.provider.dto.ProviderListDTO;
import com.starry.provider.entity.Provider;

/**
 * 模型提供商 Service 接口
 */
public interface ProviderService {

    /**
     * 创建提供商
     */
    Provider create(Provider provider);

    /**
     * 分页列表查询，支持按 type 和 enabled 筛选
     */
    PageResult<ProviderListDTO> page(Integer page, Integer pageSize, String type, Integer enabled);

    /**
     * 详情查询，返回关联的 modelConfig 列表和 providerHealth 信息
     */
    ProviderDetailDTO getById(Long id);

    /**
     * 更新提供商
     */
    Provider update(Long id, Provider provider);

    /**
     * 删除提供商
     */
    void delete(Long id);

    /**
     * 连通性测试（按 ID 查询后测试）
     */
    Result<ConnectionTestVO> testConnection(Long id);

    /**
     * 连通性测试（直接传入 Provider）
     */
    Result<ConnectionTestVO> testConnection(Provider provider);
}
