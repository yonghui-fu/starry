package com.starry.knowledge.service;

import com.starry.knowledge.entity.KnowledgeBase;
import com.starry.common.dto.PageResult;

/**
 * 知识库 Service 接口
 */
public interface KnowledgeBaseService {

    /**
     * 创建知识库
     */
    KnowledgeBase create(KnowledgeBase knowledgeBase);

    /**
     * 分页查询知识库列表
     */
    PageResult<KnowledgeBase> page(Integer page, Integer pageSize, String name);

    /**
     * 查询单个知识库详情
     */
    KnowledgeBase getById(Long id);

    /**
     * 更新知识库
     */
    KnowledgeBase update(Long id, KnowledgeBase knowledgeBase);

    /**
     * 删除知识库（逻辑删除 + 级联删除关联的 document）
     */
    void delete(Long id);
}
