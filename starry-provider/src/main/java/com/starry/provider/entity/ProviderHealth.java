package com.starry.provider.entity;

import com.baomidou.mybatisplus.annotation.*;
import lombok.Data;

import java.io.Serializable;
import java.time.LocalDateTime;

/**
 * 供应商健康状态实体
 */
@Data
@TableName("provider_health")
public class ProviderHealth implements Serializable {

    /**
     * 主键
     */
    @TableId(type = IdType.AUTO)
    private Long id;

    /**
     * 供应商 ID
     */
    private Long providerId;

    /**
     * 状态：UP/DOWN/DEGRADED/UNKNOWN
     */
    private String status;

    /**
     * 最后探测时间
     */
    private LocalDateTime lastCheckAt;

    /**
     * 最后成功时间
     */
    private LocalDateTime lastSuccessAt;

    /**
     * 连续失败次数
     */
    private Integer failCount;

    /**
     * 最近一次延迟 ms
     */
    private Integer latencyMs;

    /**
     * 最近失败原因
     */
    private String errorMessage;

    /**
     * 更新时间
     */
    @TableField(fill = FieldFill.INSERT_UPDATE)
    private LocalDateTime updatedAt;
}