package com.starry.knowledge.service;

import com.starry.knowledge.entity.Document;
import com.starry.knowledge.entity.DocumentChunk;
import com.starry.common.dto.PageResult;

import java.util.List;

/**
 * 文档 Service 接口
 */
public interface DocumentService {

    /**
     * 上传文档（异步）
     * - 校验文件类型和大小
     * - 文件落盘到 upload 目录
     * - 创建 document 记录（status=PENDING）
     * - 提交异步任务处理
     */
    Document upload(Long kbId, String fileName, String fileType, long fileSize, byte[] fileContent);

    /**
     * 分页查询知识库下的文档列表
     */
    PageResult<Document> pageByKbId(Long kbId, Integer page, Integer pageSize);

    /**
     * 查询单个文档详情
     */
    Document getById(Long id);

    /**
     * 查询文档的分块列表
     */
    List<DocumentChunk> getChunks(Long documentId);

    /**
     * 删除文档（逻辑删除 + 删除 pgvector 中的 chunk）
     */
    void delete(Long id);

    /**
     * 检索知识库相关片段
     *
     * @param knowledgeBaseId 知识库 ID
     * @param query           查询文本
     * @param topK            返回条数
     * @return 拼接的文本内容
     */
    String search(Long knowledgeBaseId, String query, Integer topK);
}
