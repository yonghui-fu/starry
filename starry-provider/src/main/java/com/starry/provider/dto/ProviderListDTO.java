package com.starry.provider.dto;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.fasterxml.jackson.annotation.JsonUnwrapped;
import com.starry.provider.entity.ModelConfig;
import com.starry.provider.entity.Provider;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.io.Serializable;
import java.util.List;

/**
 * 提供商列表 DTO，包含模型数和健康状态
 */
@Data
@NoArgsConstructor
@AllArgsConstructor
@JsonIgnoreProperties(ignoreUnknown = true)
public class ProviderListDTO implements Serializable {

    @JsonUnwrapped
    private Provider provider;

    private Integer modelCount;
    private String healthStatus;
    private List<ModelConfig> modelList;
}
