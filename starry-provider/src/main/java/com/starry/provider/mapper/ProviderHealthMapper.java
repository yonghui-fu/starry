package com.starry.provider.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.starry.provider.entity.ProviderHealth;
import org.apache.ibatis.annotations.Mapper;

/**
 * 供应商健康状态 Mapper
 */
@Mapper
public interface ProviderHealthMapper extends BaseMapper<ProviderHealth> {
}