package com.starry.knowledge.service.impl;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.starry.knowledge.entity.Document;
import com.starry.knowledge.entity.DocumentChunk;
import com.starry.knowledge.entity.KnowledgeBase;
import com.starry.knowledge.mapper.DocumentMapper;
import com.starry.knowledge.mapper.KnowledgeBaseMapper;
import com.starry.knowledge.service.DocumentService;
import com.starry.provider.adapter.ProviderAdapterFactory;
import com.starry.provider.entity.Provider;
import com.starry.provider.entity.ModelConfig;
import com.starry.provider.mapper.ModelConfigMapper;
import com.starry.provider.mapper.ProviderMapper;
import com.starry.common.dto.PageResult;
import com.starry.common.exception.BizException;
import com.starry.common.exception.ErrorCode;
import com.starry.common.util.TokenCounter;
import org.apache.pdfbox.Loader;
import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.text.PDFTextStripper;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.scheduling.annotation.Async;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

/**
 * 文档 Service 实现
 */
@Service
public class DocumentServiceImpl implements DocumentService {

    private static final Logger log = LoggerFactory.getLogger(DocumentServiceImpl.class);

    /** 允许的文件类型 */
    private static final List<String> ALLOWED_FILE_TYPES = List.of("txt", "md", "pdf");
    /** 最大文件大小 10MB */
    private static final long MAX_FILE_SIZE = 10 * 1024 * 1024;
    /** 上传目录 */
    private static final String UPLOAD_DIR = "upload";

    /** 向量化每批最大条数 */
    private static final int EMBED_BATCH_SIZE = 100;

    /** 段落分割符 */
    private static final String PARAGRAPH_SEPARATOR = "\n\n";

    @Autowired
    DocumentMapper documentMapper;

    @Autowired
    KnowledgeBaseMapper knowledgeBaseMapper;

    @Autowired
    ProviderMapper providerMapper;

    @Autowired
    ModelConfigMapper modelConfigMapper;

    @Autowired
    ProviderAdapterFactory providerAdapterFactory;

    @Autowired
    @Qualifier("pgJdbcTemplate")
    JdbcTemplate pgJdbcTemplate;

    // ══════════════════════════════════════════════════════
    // 对外接口
    // ══════════════════════════════════════════════════════

    @Override
    @Transactional
    public Document upload(Long kbId, String fileName, String fileType, long fileSize, byte[] fileContent) {
        // 校验知识库存在
        KnowledgeBase kb = knowledgeBaseMapper.selectById(kbId);
        if (kb == null || kb.getDeleted() != 0) {
            throw new BizException(ErrorCode.KNOWLEDGE_NOT_FOUND);
        }

        // 校验文件类型
        if (!ALLOWED_FILE_TYPES.contains(fileType.toLowerCase())) {
            throw new BizException(ErrorCode.PARAM_ERROR, "不支持的文件类型，仅支持 txt/md/pdf");
        }

        // 校验文件大小
        if (fileSize > MAX_FILE_SIZE) {
            throw new BizException(ErrorCode.PARAM_ERROR, "文件大小不能超过 10MB");
        }

        // 保存文件到 upload 目录
        String savedFileName = UUID.randomUUID() + "_" + fileName;
        Path uploadPath = Paths.get(UPLOAD_DIR, savedFileName);
        try {
            Files.createDirectories(uploadPath.getParent());
            Files.write(uploadPath, fileContent);
        } catch (IOException e) {
            log.error("文件保存失败: {}", e.getMessage(), e);
            throw new BizException(ErrorCode.INTERNAL_ERROR, "文件保存失败");
        }

        // 创建 document 记录
        Document document = new Document();
        document.setKnowledgeBaseId(kbId);
        document.setName(fileName);
        document.setFileType(fileType.toLowerCase());
        document.setFileSize(fileSize);
        document.setStatus("PENDING");
        document.setChunkCount(0);
        document.setErrorMessage("");
        documentMapper.insert(document);

        // 提交异步任务处理文档
        processDocumentAsync(document.getId(), uploadPath.toString(), fileType.toLowerCase());

        return document;
    }

    @Override
    public PageResult<Document> pageByKbId(Long kbId, Integer page, Integer pageSize) {
        LambdaQueryWrapper<Document> wrapper = new LambdaQueryWrapper<>();
        wrapper.eq(Document::getKnowledgeBaseId, kbId);
        wrapper.eq(Document::getDeleted, 0);
        wrapper.orderByDesc(Document::getCreatedAt);

        Page<Document> p = new Page<>(page, pageSize);
        Page<Document> result = documentMapper.selectPage(p, wrapper);
        return PageResult.of(
                result.getRecords(),
                result.getTotal(),
                (int) result.getCurrent(),
                (int) result.getSize()
        );
    }

    @Override
    public Document getById(Long id) {
        Document document = documentMapper.selectById(id);
        if (document == null || document.getDeleted() != 0) {
            throw new BizException(ErrorCode.KNOWLEDGE_DOCUMENT_NOT_FOUND);
        }
        return document;
    }

    @Override
    public List<DocumentChunk> getChunks(Long documentId) {
        // 先检查文档存在
        getById(documentId);

        // 通过 pgvector 数据源的 JdbcTemplate 查询
        String sql = "SELECT id, knowledge_base_id, document_id, chunk_index, content, embedding, token_count, deleted, created_at " +
                     "FROM document_chunk WHERE document_id = ? AND deleted = 0 ORDER BY chunk_index";
        return pgJdbcTemplate.query(sql, (rs, rowNum) -> {
            DocumentChunk chunk = new DocumentChunk();
            chunk.setId(rs.getLong("id"));
            chunk.setKnowledgeBaseId(rs.getLong("knowledge_base_id"));
            chunk.setDocumentId(rs.getLong("document_id"));
            chunk.setChunkIndex(rs.getInt("chunk_index"));
            chunk.setContent(rs.getString("content"));
            // embedding 为 pgvector VECTOR 类型，MyBatis-Plus 无法直接映射，设为 null
            chunk.setEmbedding(null);
            chunk.setTokenCount(rs.getInt("token_count"));
            chunk.setDeleted(rs.getInt("deleted"));
            chunk.setCreatedAt(rs.getTimestamp("created_at").toLocalDateTime());
            return chunk;
        }, documentId);
    }

    @Override
    @Transactional
    public void delete(Long id) {
        // 校验文档存在
        getById(id);

        // 逻辑删除 MySQL 中的 document
        documentMapper.deleteById(id);

        // 逻辑删除 pgvector 中的 chunk
        String sql = "UPDATE document_chunk SET deleted = 1 WHERE document_id = ? AND deleted = 0";
        pgJdbcTemplate.update(sql, id);
    }

    @Override
    public String search(Long knowledgeBaseId, String query, Integer topK) {
        if (topK == null || topK <= 0) {
            topK = 3;
        }

        // 1. 获取 embedding 模型
        ModelConfig embeddingModel = findEmbeddingModel();
        if (embeddingModel == null) {
            throw new BizException(ErrorCode.INTERNAL_ERROR, "未配置向量化模型");
        }

        Provider provider = providerMapper.selectById(embeddingModel.getProviderId());
        if (provider == null || provider.getEnabled() != 1) {
            throw new BizException(ErrorCode.INTERNAL_ERROR, "向量化模型对应的提供商未启用或不存在");
        }

        // 2. 向量化查询文本
        List<float[]> vectors = providerAdapterFactory.embed(List.of(query), embeddingModel.getModelId(), provider);
        if (vectors.isEmpty() || vectors.get(0) == null) {
            return "";
        }
        String queryVectorStr = arrayToPgVector(vectors.get(0));

        // 3. pgvector 相似度查询，过滤相似度 < 0.75
        String sql = """
            SELECT content,
                   1 - (embedding <=> ?::vector) AS similarity
            FROM document_chunk
            WHERE knowledge_base_id = ? AND deleted = 0
            ORDER BY embedding <=> ?::vector
            LIMIT ?
            """;
        List<String> chunks = pgJdbcTemplate.query(sql, (rs, rowNum) -> {
                    float similarity = rs.getFloat("similarity");
                    if (similarity >= 0.75f) {
                        return rs.getString("content");
                    }
                    return null;
                }, queryVectorStr, knowledgeBaseId, queryVectorStr, topK)
                .stream()
                .filter(c -> c != null)
                .toList();

        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < chunks.size(); i++) {
            sb.append("[").append(i + 1).append("] ").append(chunks.get(i));
            if (i < chunks.size() - 1) {
                sb.append("\n");
            }
        }
        return sb.toString();
    }

    // ══════════════════════════════════════════════════════
    // 管线入口（异步）
    // ══════════════════════════════════════════════════════

    /**
     * 文档处理管线（异步执行）。
     * 五步串联：状态更新 → 解析 → 分块 → 向量化 → 存储。
     */
    @Async("docExecutor")
    public void processDocumentAsync(Long documentId, String filePath, String fileType) {
        log.info("[管线] 文档处理开始: documentId={}", documentId);

        try {
            // 步骤1: 状态更新为 PROCESSING
            step1UpdateStatus(documentId, "PROCESSING", "");

            // 步骤2: 解析文本
            String text = step2ExtractText(documentId, filePath, fileType);

            // 步骤3: 分块
            List<ChunkDTO> chunks = step3SplitChunks(text);

            // 步骤4: 向量化
            List<ChunkDTO> chunksWithEmbed = step4EmbedChunks(chunks, documentId);

            // 步骤5: 存储
            step5SaveChunks(documentId, chunksWithEmbed);

            log.info("[管线] 文档处理完成: documentId={}, chunkCount={}", documentId, chunksWithEmbed.size());

        } catch (Exception e) {
            // 任何环节失败都不影响线程池中其他文档处理
            log.error("[管线] 文档处理失败: documentId={}, error={}", documentId, e.getMessage(), e);
        }
    }

    // ══════════════════════════════════════════════════════
    // 步骤1: 状态更新
    // ══════════════════════════════════════════════════════

    private void step1UpdateStatus(Long documentId, String status, String errorMessage) {
        Document doc = new Document();
        doc.setId(documentId);
        doc.setStatus(status);
        doc.setErrorMessage(errorMessage != null ? errorMessage : "");
        documentMapper.updateById(doc);
    }

    // ══════════════════════════════════════════════════════
    // 步骤2: 解析文本
    // ══════════════════════════════════════════════════════

    /**
     * 从文件提取纯文本。
     *
     * @return 纯文本内容
     * @throws BizException 解析失败时抛出，errorMessage 会被写入 document.error_message
     */
    private String step2ExtractText(Long documentId, String filePath, String fileType) {
        log.info("[管线-解析] documentId={}, filePath={}, fileType={}", documentId, filePath, fileType);

        try {
            if ("txt".equalsIgnoreCase(fileType) || "md".equalsIgnoreCase(fileType)) {
                return extractTextFromTxt(filePath);
            } else if ("pdf".equalsIgnoreCase(fileType)) {
                return extractTextFromPdf(documentId, filePath);
            } else {
                throw new BizException(ErrorCode.PARAM_ERROR, "不支持的文件类型: " + fileType);
            }
        } catch (BizException e) {
            // 业务异常直接抛出，记录到状态
            step1UpdateStatus(documentId, "FAILED", e.getMessage());
            throw e;
        } catch (Exception e) {
            // 其他异常也记录到状态
            String msg = "解析文件失败: " + e.getMessage();
            step1UpdateStatus(documentId, "FAILED", msg);
            throw new BizException(ErrorCode.INTERNAL_ERROR, msg);
        }
    }

    private String extractTextFromTxt(String filePath) throws IOException {
        byte[] bytes = Files.readAllBytes(Paths.get(filePath));
        return new String(bytes, StandardCharsets.UTF_8);
    }

    private String extractTextFromPdf(Long documentId, String filePath) throws IOException {
        try (PDDocument document = Loader.loadPDF(Paths.get(filePath).toFile())) {
            // 检查是否加密
            if (document.isEncrypted()) {
                throw new BizException(ErrorCode.INTERNAL_ERROR, "PDF 文件已加密，无法解析");
            }

            PDFTextStripper stripper = new PDFTextStripper();
            String text = stripper.getText(document);

            // 扫描版 PDF（提取文字为空）
            if (text == null || text.trim().isEmpty()) {
                throw new BizException(ErrorCode.INTERNAL_ERROR, "PDF 为扫描版图片，不支持解析");
            }

            return text;
        } catch (BizException e) {
            throw e;
        } catch (Exception e) {
            throw new BizException(ErrorCode.INTERNAL_ERROR, "PDF 解析失败: " + e.getMessage());
        }
    }

    // ══════════════════════════════════════════════════════
    // 步骤3: 分块
    // ══════════════════════════════════════════════════════

    /**
     * 文档分块：段落 > 句子 > chunk_size。
     * chunk_size=512 token，overlap=64 token（仅同级别切分时添加）。
     *
     * 三级拆分逻辑：
     * 1. 按 \n\n 切段落 → 超长进入步骤2
     * 2. 按句子切分段 → 超长进入步骤3
     * 3. 按 chunk_size 硬切 → 切片之间加 overlap
     */
    private List<ChunkDTO> step3SplitChunks(String text) {
        if (text == null || text.isBlank()) {
            return List.of();
        }

        // chunk size 和 overlap 按 token 计
        int chunkSize = 512;
        int overlap = 64;

        // 第1步：按段落分割
        String[] paragraphs = text.split(PARAGRAPH_SEPARATOR, -1);
        List<ChunkDTO> result = new ArrayList<>();

        for (String para : paragraphs) {
            if (para.isBlank()) {
                continue;
            }

            if (TokenCounter.count(para) <= chunkSize) {
                // 段落 ≤ chunkSize：直接作为 chunk
                result.add(new ChunkDTO(para.trim(), result.size()));
            } else {
                // 段落 > chunkSize：进入步骤2，按句子切分
                splitBySentences(para, chunkSize, overlap, result);
            }
        }

        return result;
    }

    /**
     * 步骤2：按句子切分超长段落。
     * - 句子 ≤ chunkSize：累积到 buffer，凑够或遇句号输出，加 overlap
     * - 句子 > chunkSize：进入步骤3，按 chunkSize 硬切
     */
    private void splitBySentences(String text, int chunkSize, int overlap, List<ChunkDTO> result) {
        // 提取所有句子
        List<String> sentences = extractSentences(text);

        String carryover = "";
        StringBuilder buffer = new StringBuilder();

        for (String sentence : sentences) {
            int sentenceTokens = TokenCounter.count(sentence);
            if (sentenceTokens > chunkSize) {
                // 句子本身就超长 → 进入步骤3硬切
                if (buffer.length() > 0) {
                    String chunkText = carryover + buffer.toString().trim();
                    result.add(new ChunkDTO(chunkText, result.size()));
                    carryover = getOverlapText(buffer.toString(), overlap);
                    buffer.setLength(0);
                }
                splitByChunkSize(sentence, chunkSize, overlap, result);
            } else {
                String newBuffer = buffer.length() > 0 ? buffer + " " + sentence : sentence;
                if (TokenCounter.count(newBuffer) <= chunkSize) {
                    // 累积到 buffer
                    buffer.setLength(0);
                    buffer.append(newBuffer);
                } else {
                    // buffer 满了，输出当前 chunk
                    String chunkText = carryover + buffer.toString().trim();
                    result.add(new ChunkDTO(chunkText, result.size()));
                    carryover = getOverlapText(buffer.toString(), overlap);

                    // 重新以当前句子开始新 buffer
                    buffer.setLength(0);
                    buffer.append(sentence);
                }
            }
        }

        // 输出剩余 buffer
        if (buffer.length() > 0) {
            result.add(new ChunkDTO(carryover + buffer.toString().trim(), result.size()));
        }
    }

    /**
     * 步骤3：按 chunkSize 硬切超长内容，切片之间加 overlap。
     */
    private void splitByChunkSize(String text, int chunkSize, int overlap, List<ChunkDTO> result) {
        String carryover = "";
        int start = 0;

        while (start < text.length()) {
            // 找到不超过 chunkSize 的最大子串（按 token 计）
            int end = findTokenBoundary(text, start, chunkSize);
            String sub = carryover + text.substring(start, end);

            result.add(new ChunkDTO(sub.trim(), result.size()));

            if (end >= text.length()) {
                break;
            }

            // overlap 取本块末尾
            carryover = getOverlapText(sub, overlap);

            // 推进窗口（减去 overlap 部分）
            start = end;
        }
    }

    /**
     * 获取文本末尾的 overlap 字符数（基于 token 估算 overlap 大约对应多少字符）。
     * 这里取 chunk 的后半部分作为 overlap。
     */
    private String getOverlapText(String text, int overlapTokens) {
        if (text == null || text.isBlank() || overlapTokens <= 0) {
            return "";
        }
        // 估算 overlapTokens 对应的字符数（按 1 token ≈ 4 字符）
        int overlapChars = overlapTokens * 4;
        if (text.length() <= overlapChars) {
            return text;
        }
        return text.substring(text.length() - overlapChars);
    }

    /**
     * 从 start 位置开始，找到按 token 计不超过 maxTokens 的最大字符边界。
     * 使用二分查找找到精确的 token 边界。
     */
    private int findTokenBoundary(String text, int start, int maxTokens) {
        if (start >= text.length()) {
            return text.length();
        }
        int low = start;
        int high = text.length();
        int result = start;

        while (low < high) {
            int mid = (low + high + 1) / 2;
            String sub = text.substring(start, mid);
            if (TokenCounter.count(sub) <= maxTokens) {
                result = mid;
                low = mid;
            } else {
                high = mid - 1;
            }
        }

        return result;
    }

    /**
     * 提取文本中的所有句子。
     */
    private List<String> extractSentences(String text) {
        List<String> sentences = new ArrayList<>();
        int sentenceStart = 0;

        for (int i = 0; i < text.length(); i++) {
            char c = text.charAt(i);
            boolean isSentenceEnd = false;

            if (c == '。' || c == '！' || c == '？') {
                isSentenceEnd = true;
                i++;
            } else if ((c == '.' || c == '?' || c == '!') && i == text.length() - 1) {
                isSentenceEnd = true;
                i++;
            }

            if (isSentenceEnd) {
                String sentence = text.substring(sentenceStart, i).trim();
                if (!sentence.isEmpty()) {
                    sentences.add(sentence);
                }
                sentenceStart = i;
            }
        }

        // 剩余不完整句子
        if (sentenceStart < text.length()) {
            String remaining = text.substring(sentenceStart).trim();
            if (!remaining.isEmpty()) {
                sentences.add(remaining);
            }
        }

        return sentences;
    }

    // ══════════════════════════════════════════════════════
    // 步骤4: 向量化
    // ══════════════════════════════════════════════════════

    /**
     * 向量化：分批调用 Embedding API，每批最多 100 条。
     * API 返回的 data[] 按 index 字段排序后再与原始列表对应。
     */
    private List<ChunkDTO> step4EmbedChunks(List<ChunkDTO> chunks, Long documentId) {
        if (chunks.isEmpty()) {
            return chunks;
        }

        log.info("[管线-向量化] documentId={}, chunkCount={}", documentId, chunks.size());

        // 获取模型配置（默认取第一个启用的 Provider 下的 embedding 模型）
        ModelConfig embeddingModel = findEmbeddingModel();
        if (embeddingModel == null) {
            throw new BizException(ErrorCode.INTERNAL_ERROR, "未配置向量化模型，请先在管理端配置 Embedding 模型");
        }

        Provider provider = providerMapper.selectById(embeddingModel.getProviderId());
        if (provider == null || provider.getEnabled() != 1) {
            throw new BizException(ErrorCode.INTERNAL_ERROR, "向量化模型对应的提供商未启用或不存在");
        }

        List<ChunkDTO> allWithEmbed = new ArrayList<>();
        for (int i = 0; i < chunks.size(); i += EMBED_BATCH_SIZE) {
            int end = Math.min(i + EMBED_BATCH_SIZE, chunks.size());
            List<ChunkDTO> batch = chunks.subList(i, end);

            List<String> texts = batch.stream().map(dto -> dto.content).toList();
            List<float[]> vectors = providerAdapterFactory.embed(texts, embeddingModel.getModelId(), provider);

            if (vectors.size() != batch.size()) {
                throw new BizException(ErrorCode.INTERNAL_ERROR,
                        "向量化返回数量与输入不一致，输入=" + batch.size() + "，输出=" + vectors.size());
            }

            for (int j = 0; j < batch.size(); j++) {
                batch.get(j).embedding = vectors.get(j);
            }

            allWithEmbed.addAll(batch);
            log.info("[管线-向量化] documentId={}, batch {}-{} 完成", documentId, i, end);
        }

        return allWithEmbed;
    }

    private ModelConfig findEmbeddingModel() {
        // 查第一个启用状态的 embedding 模型
        LambdaQueryWrapper<ModelConfig> wrapper = new LambdaQueryWrapper<>();
        wrapper.eq(ModelConfig::getEnabled, 1);
        wrapper.last("LIMIT 1");
        return modelConfigMapper.selectOne(wrapper);
    }

    // ══════════════════════════════════════════════════════
    // 步骤5: 存储
    // ══════════════════════════════════════════════════════

    /**
     * 批量写入 document_chunk（包含 embedding 向量）。
     */
    private void step5SaveChunks(Long documentId, List<ChunkDTO> chunks) {
        if (chunks.isEmpty()) {
            step1UpdateStatus(documentId, "DONE", "");
            updateChunkCount(documentId, 0);
            return;
        }

        log.info("[管线-存储] documentId={}, chunkCount={}", documentId, chunks.size());

        // 获取 knowledge_base_id（从 document 查）
        Document doc = documentMapper.selectById(documentId);
        Long knowledgeBaseId = doc.getKnowledgeBaseId();

        // 直接通过 pgJdbcTemplate 批量插入 document_chunk（embedding 直接存在同一张表）
        for (int i = 0; i < chunks.size(); i++) {
            ChunkDTO dto = chunks.get(i);
            String vectorStr = arrayToPgVector(dto.embedding);
            int tokenCount = TokenCounter.count(dto.content);

            String sql = "INSERT INTO document_chunk (knowledge_base_id, document_id, chunk_index, content, embedding, token_count, deleted) " +
                        "VALUES (?, ?, ?, ?, ?::vector, ?, 0)";

            pgJdbcTemplate.update(sql, knowledgeBaseId, documentId, dto.chunkIndex, dto.content, vectorStr, tokenCount);
        }

        // 更新状态为 DONE
        step1UpdateStatus(documentId, "DONE", "");
        updateChunkCount(documentId, chunks.size());

        log.info("[管线-存储] documentId={} 完成，分块数={}", documentId, chunks.size());
    }

    private String arrayToPgVector(float[] vector) {
        StringBuilder sb = new StringBuilder("[");
        for (int i = 0; i < vector.length; i++) {
            if (i > 0) sb.append(",");
            sb.append(vector[i]);
        }
        sb.append("]");
        return sb.toString();
    }

    private void updateChunkCount(Long documentId, int count) {
        Document doc = new Document();
        doc.setId(documentId);
        doc.setChunkCount(count);
        documentMapper.updateById(doc);
    }

    // ══════════════════════════════════════════════════════
    // 内部 DTO
    // ══════════════════════════════════════════════════════

    /**
     * 分块 DTO，用于管线内部环节间传递。
     */
    private static class ChunkDTO {
        String content;
        int chunkIndex;
        float[] embedding;

        ChunkDTO(String content, int chunkIndex) {
            this.content = content;
            this.chunkIndex = chunkIndex;
        }
    }
}
