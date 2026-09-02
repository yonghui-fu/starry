package com.starry.workflow.dto;

import com.starry.workflow.entity.Workflow;
import lombok.Getter;
import lombok.RequiredArgsConstructor;

import java.time.LocalDateTime;

/**
 * 工作流列表 DTO
 */
@Getter
@RequiredArgsConstructor
public class WorkflowListDTO {

    private final Long id;
    private final String name;
    private final String description;
    private final String status;
    private final LocalDateTime createdAt;
    private final LocalDateTime updatedAt;

    public static WorkflowListDTO from(Workflow workflow) {
        return new WorkflowListDTO(
                workflow.getId(),
                workflow.getName(),
                workflow.getDescription(),
                workflow.getStatus(),
                workflow.getCreatedAt(),
                workflow.getUpdatedAt()
        );
    }
}
