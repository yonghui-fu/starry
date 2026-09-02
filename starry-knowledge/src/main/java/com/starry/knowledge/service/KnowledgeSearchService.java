package com.starry.knowledge.service;

/**
 * 知识库检索 Service 接口
 */
public interface KnowledgeSearchService {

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
