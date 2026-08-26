package com.starry.demo.entity;

import com.starry.common.entity.BaseEntity;
import lombok.Data;

/**
 * 示例实体，用于演示 CRUD 功能。
 */
@Data
public class DemoItem extends BaseEntity {

    /**
     * 名称
     */
    private String name;

    /**
     * 状态：0=禁用 1=启用
     */
    private Integer status;
}
