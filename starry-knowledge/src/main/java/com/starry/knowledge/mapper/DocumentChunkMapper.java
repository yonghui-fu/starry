package com.starry.knowledge.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.starry.knowledge.entity.DocumentChunk;
import org.apache.ibatis.annotations.Mapper;

/**
 * 文档分块 Mapper
 */
@Mapper
public interface DocumentChunkMapper extends BaseMapper<DocumentChunk> {
}
