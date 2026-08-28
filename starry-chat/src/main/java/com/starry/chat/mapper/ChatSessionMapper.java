package com.starry.chat.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.starry.chat.dto.SessionWithAgentName;
import com.starry.chat.entity.ChatSession;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Select;

import java.util.List;

@Mapper
public interface ChatSessionMapper extends BaseMapper<ChatSession> {

    @Select("SELECT s.id, s.agent_id, s.title, s.status, s.created_at, a.name AS agent_name " +
            "FROM chat_session s " +
            "LEFT JOIN agent a ON a.id = s.agent_id " +
            "WHERE s.deleted = 0 " +
            "ORDER BY s.created_at DESC")
    List<SessionWithAgentName> selectSessionsWithAgentName();
}
