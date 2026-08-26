package com.starry.provider.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.starry.provider.entity.Provider;
import org.apache.ibatis.annotations.Mapper;

/**
 * 模型提供商 Mapper
 */
@Mapper
public interface ProviderMapper extends BaseMapper<Provider> {
}