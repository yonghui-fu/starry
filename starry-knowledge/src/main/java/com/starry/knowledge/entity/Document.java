package com.starry.knowledge.entity;

import com.baomidou.mybatisplus.annotation.TableName;
import com.starry.common.entity.BaseEntity;
import lombok.Data;
import lombok.EqualsAndHashCode;

/**
 * 文档实体
 */
@Data
@EqualsAndHashCode(callSuper = true)
@TableName(value = "document")
public class Document extends BaseEntity {

    /**
     * 所属知识库 ID
     */
    private Long knowledgeBaseId;

    /**
     * 文档名称
     */
    private String name;

    /**
     * 文件类型: txt / pdf / md
     */
    private String fileType;

    /**
     * 文件大小(字节)
     */
    private Long fileSize;

    /**
     * 状态: PENDING / PROCESSING / DONE / FAILED
     */
    private String status;

    /**
     * 错误信息
     */
    private String errorMessage;

    /**
     * 分段数量
     */
    private Integer chunkCount;
}
