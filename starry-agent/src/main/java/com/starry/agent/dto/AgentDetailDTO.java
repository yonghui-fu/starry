package com.starry.agent.dto;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.starry.agent.entity.Agent;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.io.Serializable;
import java.util.List;

/**
 * Agent 详情 DTO，包含关联的工具列表
 */
@Data
@NoArgsConstructor
@AllArgsConstructor
@JsonIgnoreProperties(ignoreUnknown = true)
public class AgentDetailDTO implements Serializable {

    private Agent agent;
    private List<AgentToolVO> tools;

    @Data
    @NoArgsConstructor
    @AllArgsConstructor
    @JsonIgnoreProperties(ignoreUnknown = true)
    public static class AgentToolVO implements Serializable {
        private Long id;
        private String name;
        private String type;
    }
}
