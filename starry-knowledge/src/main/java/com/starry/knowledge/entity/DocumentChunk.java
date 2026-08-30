package com.starry.knowledge.entity;

import com.baomidou.mybatisplus.annotation.TableName;
import com.starry.common.entity.BaseEntity;
import lombok.Data;
import lombok.EqualsAndHashCode;

import java.time.LocalDateTime;

/**
 * 文档分块实体（对应 PostgreSQL document_chunk 表，向量直接存储在 embedding 字段）
 */
@Data
@EqualsAndHashCode(callSuper = true)
@TableName(value = "document_chunk")
public class DocumentChunk extends BaseEntity {

    /**
     * 所属知识库 ID（冗余，检索时免 JOIN）
     */
    private Long knowledgeBaseId;

    /**
     * 所属文档 ID
     */
    private Long documentId;

    /**
     * 分块序号
     */
    private Integer chunkIndex;

    /**
     * 分块内容
     */
    private String content;

    /**
     * 向量化后的向量（pgvector VECTOR(1536) 类型，MyBatis-Plus 无法映射，纯 JdbcTemplate 操作）
     */
    private float[] embedding;

    /**
     * 分块 token 数
     */
    private Integer tokenCount;

    /**
     * 逻辑删除: 0=正常 1=删除
     */
    private Integer deleted;

    /**
     * 创建时间
     */
    private LocalDateTime createdAt;
}
