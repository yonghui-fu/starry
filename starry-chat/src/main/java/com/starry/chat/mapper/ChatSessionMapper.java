package com.starry.chat.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.starry.chat.entity.ChatSession;
import org.apache.ibatis.annotations.Mapper;

@Mapper
public interface ChatSessionMapper extends BaseMapper<ChatSession> {
}
