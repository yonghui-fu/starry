package com.starry.workflow.engine.executor;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.starry.knowledge.service.DocumentService;
import com.starry.workflow.engine.ExecutionContext;
import com.starry.workflow.engine.NodeExecutor;
import com.starry.workflow.entity.WorkflowNode;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Component;

/**
 * 知识库检索节点执行器
 */
@Slf4j
@Component
public class KnowledgeNodeExecutor implements NodeExecutor {

    @Autowired
    DocumentService documentService;
    @Autowired
    ObjectMapper objectMapper;

    @Override
    public void execute(WorkflowNode node, Object config, ExecutionContext ctx) {
        KnowledgeNodeConfig cfg = objectMapper.convertValue(config, KnowledgeNodeConfig.class);

        String query = ctx.resolve(cfg.query);

        String result = documentService.search(cfg.knowledgeBaseId, query, cfg.topK);

        ctx.set(node.getNodeKey(), cfg.outputVariable, result);
        log.info("[KnowledgeNode] nodeKey={} kbId={} output={}", node.getNodeKey(), cfg.knowledgeBaseId, cfg.outputVariable);
    }

    @Override
    public String nodeType() {
        return "KNOWLEDGE_BASE";
    }

    public record KnowledgeNodeConfig(
            Long knowledgeBaseId,
            String query,
            Integer topK,
            String outputVariable
    ) {}
}
