package com.starry.demo.dto;

import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import lombok.Data;

/**
 * 更新 DemoItem 请求参数。
 */
@Data
public class DemoItemUpdateReq {

    @NotNull(message = "ID不能为空")
    private Long id;

    @Size(max = 100, message = "名称最多100字符")
    private String name;

    private Integer status;
}