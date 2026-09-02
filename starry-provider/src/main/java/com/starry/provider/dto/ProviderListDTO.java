package com.starry.provider.dto;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.fasterxml.jackson.annotation.JsonTypeInfo;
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

    // @JsonUnwrapped 与 default typing 的类型信息冲突（Redis JSON 序列化会抛异常），
    // Id.NONE 声明该属性不参与类型信息写入/读取，HTTP 层无 default typing，不受影响
    @JsonUnwrapped
    @JsonTypeInfo(use = JsonTypeInfo.Id.NONE)
    private Provider provider;

    private Integer modelCount;
    private String healthStatus;
    private List<ModelConfig> modelList;
}
