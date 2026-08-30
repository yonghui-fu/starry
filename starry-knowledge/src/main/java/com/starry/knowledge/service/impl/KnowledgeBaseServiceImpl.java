package com.starry.knowledge.service.impl;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.starry.knowledge.entity.Document;
import com.starry.knowledge.entity.KnowledgeBase;
import com.starry.knowledge.mapper.DocumentMapper;
import com.starry.knowledge.mapper.KnowledgeBaseMapper;
import com.starry.knowledge.service.KnowledgeBaseService;
import com.starry.common.dto.PageResult;
import com.starry.common.exception.BizException;
import com.starry.common.exception.ErrorCode;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * 知识库 Service 实现
 */
@Service
public class KnowledgeBaseServiceImpl implements KnowledgeBaseService {

    @Autowired
    KnowledgeBaseMapper knowledgeBaseMapper;

    @Autowired
    DocumentMapper documentMapper;

    @Override
    public KnowledgeBase create(KnowledgeBase knowledgeBase) {
        // 校验名称不重复
        checkNameDuplicate(knowledgeBase.getName(), null);

        // 默认启用
        if (knowledgeBase.getEnabled() == null) {
            knowledgeBase.setEnabled(1);
        }

        knowledgeBaseMapper.insert(knowledgeBase);
        return knowledgeBase;
    }

    @Override
    public PageResult<KnowledgeBase> page(Integer page, Integer pageSize, String name) {
        LambdaQueryWrapper<KnowledgeBase> wrapper = new LambdaQueryWrapper<>();
        if (name != null && !name.isEmpty()) {
            wrapper.like(KnowledgeBase::getName, name);
        }
        wrapper.eq(KnowledgeBase::getDeleted, 0);
        wrapper.orderByDesc(KnowledgeBase::getCreatedAt);

        Page<KnowledgeBase> p = new Page<>(page, pageSize);
        Page<KnowledgeBase> result = knowledgeBaseMapper.selectPage(p, wrapper);
        return PageResult.of(
                result.getRecords(),
                result.getTotal(),
                (int) result.getCurrent(),
                (int) result.getSize()
        );
    }

    @Override
    public KnowledgeBase getById(Long id) {
        KnowledgeBase knowledgeBase = knowledgeBaseMapper.selectById(id);
        if (knowledgeBase == null || knowledgeBase.getDeleted() != 0) {
            throw new BizException(ErrorCode.KNOWLEDGE_NOT_FOUND);
        }
        return knowledgeBase;
    }

    @Override
    public KnowledgeBase update(Long id, KnowledgeBase knowledgeBase) {
        KnowledgeBase existing = knowledgeBaseMapper.selectById(id);
        if (existing == null || existing.getDeleted() != 0) {
            throw new BizException(ErrorCode.KNOWLEDGE_NOT_FOUND);
        }

        // 校验名称不重复（排除自身）
        checkNameDuplicate(knowledgeBase.getName(), id);

        knowledgeBase.setId(id);
        knowledgeBaseMapper.updateById(knowledgeBase);
        return knowledgeBaseMapper.selectById(id);
    }

    @Override
    @Transactional
    public void delete(Long id) {
        KnowledgeBase existing = knowledgeBaseMapper.selectById(id);
        if (existing == null || existing.getDeleted() != 0) {
            throw new BizException(ErrorCode.KNOWLEDGE_NOT_FOUND);
        }

        // 逻辑删除知识库
        knowledgeBaseMapper.deleteById(id);

        // 级联逻辑删除关联的 document
        LambdaQueryWrapper<Document> wrapper = new LambdaQueryWrapper<>();
        wrapper.eq(Document::getKnowledgeBaseId, id);
        wrapper.eq(Document::getDeleted, 0);
        documentMapper.delete(wrapper);
    }

    private void checkNameDuplicate(String name, Long excludeId) {
        LambdaQueryWrapper<KnowledgeBase> wrapper = new LambdaQueryWrapper<KnowledgeBase>()
                .eq(KnowledgeBase::getName, name)
                .eq(KnowledgeBase::getDeleted, 0);
        if (excludeId != null) {
            wrapper.ne(KnowledgeBase::getId, excludeId);
        }
        Long count = knowledgeBaseMapper.selectCount(wrapper);
        if (count > 0) {
            throw new BizException(ErrorCode.KNOWLEDGE_NAME_DUPLICATE);
        }
    }
}
