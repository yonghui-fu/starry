package com.hify.provider.dto;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.hify.provider.entity.ModelConfig;
import com.hify.provider.entity.Provider;
import com.hify.provider.entity.ProviderHealth;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.io.Serializable;
import java.util.List;

/**
 * 提供商详情 DTO，包含关联的模型配置和健康状态
 */
@Data
@NoArgsConstructor
@AllArgsConstructor
@JsonIgnoreProperties(ignoreUnknown = true)
public class ProviderDetailDTO implements Serializable {

    private Provider provider;
    private List<ModelConfig> modelConfigs;
    private ProviderHealth health;
}
