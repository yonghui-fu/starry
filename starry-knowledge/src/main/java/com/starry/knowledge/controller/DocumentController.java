package com.starry.knowledge.controller;

import com.starry.knowledge.entity.Document;
import com.starry.knowledge.entity.DocumentChunk;
import com.starry.knowledge.service.DocumentService;
import com.starry.common.dto.Result;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.web.bind.annotation.*;

import java.util.List;

/**
 * 文档 Controller
 */
@RestController
@RequestMapping("/api/v1/documents")
public class DocumentController {

    @Autowired
    DocumentService documentService;

    /**
     * 查询单个文档详情（含 status、chunk_count、error_message）
     */
    @GetMapping("/{id}")
    public Result<Document> getById(@PathVariable Long id) {
        Document document = documentService.getById(id);
        return Result.ok(document);
    }

    /**
     * 查询文档的分块列表
     */
    @GetMapping("/{id}/chunks")
    public Result<List<DocumentChunk>> getChunks(@PathVariable Long id) {
        List<DocumentChunk> chunks = documentService.getChunks(id);
        return Result.ok(chunks);
    }

    /**
     * 删除文档（逻辑删除 + 删除 pgvector 中的 chunk）
     */
    @DeleteMapping("/{id}")
    public Result<Void> delete(@PathVariable Long id) {
        documentService.delete(id);
        return Result.ok();
    }
}
