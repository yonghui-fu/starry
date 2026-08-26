package com.starry.demo.dto;

import com.starry.demo.entity.DemoItem;
import lombok.Data;
import java.time.LocalDateTime;

/**
 * DemoItem 响应数据。
 */
@Data
public class DemoItemRespDTO {

    private Long id;
    private String name;
    private Integer status;
    private LocalDateTime createdAt;
    private LocalDateTime updatedAt;

    public static DemoItemRespDTO fromEntity(DemoItem entity) {
        if (entity == null) {
            return null;
        }
        DemoItemRespDTO dto = new DemoItemRespDTO();
        dto.setId(entity.getId());
        dto.setName(entity.getName());
        dto.setStatus(entity.getStatus());
        dto.setCreatedAt(entity.getCreatedAt());
        dto.setUpdatedAt(entity.getUpdatedAt());
        return dto;
    }
}