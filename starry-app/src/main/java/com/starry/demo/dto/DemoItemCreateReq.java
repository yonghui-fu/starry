package com.starry.demo.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import lombok.Data;

/**
 * 创建 DemoItem 请求参数。
 */
@Data
public class DemoItemCreateReq {

    @NotBlank(message = "名称不能为空")
    @Size(max = 100, message = "名称最多100字符")
    private String name;

    private Integer status;
}
