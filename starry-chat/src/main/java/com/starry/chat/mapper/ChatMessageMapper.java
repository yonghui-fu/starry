package com.starry.chat.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.starry.chat.entity.ChatMessage;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;

import java.util.List;

@Mapper
public interface ChatMessageMapper extends BaseMapper<ChatMessage> {

    /**
     * 查询最近 N 条消息，按 createdAt 升序。
     */
    @Select("SELECT * FROM chat_message " +
            "WHERE session_id = #{sessionId} AND deleted = 0 " +
            "ORDER BY created_at DESC LIMIT #{limit}")
    List<ChatMessage> selectRecentBySessionId(@Param("sessionId") Long sessionId,
                                              @Param("limit") int limit);
}
