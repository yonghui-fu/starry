package com.starry.knowledge.controller;

import com.starry.knowledge.entity.Document;
import com.starry.knowledge.entity.KnowledgeBase;
import com.starry.knowledge.service.DocumentService;
import com.starry.knowledge.service.KnowledgeBaseService;
import com.starry.common.dto.PageResult;
import com.starry.common.dto.Result;
import com.starry.common.exception.BizException;
import com.starry.common.exception.ErrorCode;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.Size;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;

/**
 * 知识库 Controller
 */
@Validated
@RestController
@RequestMapping("/api/v1/knowledge-bases")
public class KnowledgeBaseController {

    @Autowired
    KnowledgeBaseService knowledgeBaseService;

    @Autowired
    DocumentService documentService;

    /**
     * 创建知识库
     */
    @PostMapping
    public Result<KnowledgeBase> create(@Valid @RequestBody KnowledgeBaseCreateRequest request) {
        KnowledgeBase knowledgeBase = request.toEntity();
        KnowledgeBase created = knowledgeBaseService.create(knowledgeBase);
        return Result.ok(created);
    }

    /**
     * 分页查询知识库列表
     */
    @GetMapping
    public Result<PageResult<KnowledgeBase>> page(
            @RequestParam(defaultValue = "1") @Min(1) Integer page,
            @RequestParam(defaultValue = "20") @Min(1) @Max(100) Integer pageSize,
            @RequestParam(required = false) @Size(max = 100) String name
    ) {
        PageResult<KnowledgeBase> result = knowledgeBaseService.page(page, pageSize, name);
        return Result.ok(result);
    }

    /**
     * 查询单个知识库详情
     */
    @GetMapping("/{id}")
    public Result<KnowledgeBase> getById(@PathVariable Long id) {
        KnowledgeBase knowledgeBase = knowledgeBaseService.getById(id);
        return Result.ok(knowledgeBase);
    }

    /**
     * 更新知识库
     */
    @PutMapping("/{id}")
    public Result<KnowledgeBase> update(@PathVariable Long id,
                                        @Valid @RequestBody KnowledgeBaseUpdateRequest request) {
        KnowledgeBase knowledgeBase = request.toEntity();
        KnowledgeBase updated = knowledgeBaseService.update(id, knowledgeBase);
        return Result.ok(updated);
    }

    /**
     * 删除知识库（逻辑删除 + 级联删除关联文档）
     */
    @DeleteMapping("/{id}")
    public Result<Void> delete(@PathVariable Long id) {
        knowledgeBaseService.delete(id);
        return Result.ok();
    }

    /**
     * 上传文档
     */
    @PostMapping("/{kbId}/documents")
    public Result<Document> uploadDocument(
            @PathVariable Long kbId,
            @RequestParam("file") MultipartFile file) throws Exception {
        String fileName = file.getOriginalFilename();
        if (fileName == null || fileName.isBlank()) {
            throw new BizException(ErrorCode.PARAM_ERROR, "文件名不能为空");
        }

        // 提取文件类型
        String fileType;
        if (fileName.endsWith(".txt")) {
            fileType = "txt";
        } else if (fileName.endsWith(".md")) {
            fileType = "md";
        } else if (fileName.endsWith(".pdf")) {
            fileType = "pdf";
        } else {
            throw new BizException(ErrorCode.PARAM_ERROR, "不支持的文件类型，仅支持 txt/md/pdf");
        }

        Document document = documentService.upload(
                kbId,
                fileName,
                fileType,
                file.getSize(),
                file.getBytes()
        );
        return Result.ok(document);
    }

    /**
     * 分页查询知识库下的文档列表
     */
    @GetMapping("/{kbId}/documents")
    public Result<PageResult<Document>> listDocuments(
            @PathVariable Long kbId,
            @RequestParam(defaultValue = "1") @Min(1) Integer page,
            @RequestParam(defaultValue = "20") @Min(1) @Max(100) Integer pageSize) {
        PageResult<Document> result = documentService.pageByKbId(kbId, page, pageSize);
        return Result.ok(result);
    }

    // ========== Request DTO ==========

    public record KnowledgeBaseCreateRequest(
            @Size(max = 100, message = "名称最多100字符") String name,
            @Size(max = 500, message = "描述最多500字符") String description
    ) {
        public KnowledgeBase toEntity() {
            KnowledgeBase kb = new KnowledgeBase();
            kb.setName(name);
            kb.setDescription(description);
            return kb;
        }
    }

    public record KnowledgeBaseUpdateRequest(
            @Size(max = 100, message = "名称最多100字符") String name,
            @Size(max = 500, message = "描述最多500字符") String description,
            @Min(0) @Max(1) Integer enabled
    ) {
        public KnowledgeBase toEntity() {
            KnowledgeBase kb = new KnowledgeBase();
            kb.setName(name);
            kb.setDescription(description);
            kb.setEnabled(enabled);
            return kb;
        }
    }
}
