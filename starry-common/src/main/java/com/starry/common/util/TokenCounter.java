package com.starry.common.util;

import com.knuddels.jtokkit.api.Encoding;
import com.knuddels.jtokkit.api.EncodingRegistry;
import com.knuddels.jtokkit.api.EncodingType;
import com.knuddels.jtokkit.Encodings;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Token 计数工具类，基于 jtokkit (cl100k_base)。
 * 支持 OpenAI/GPT-4 / MiniMax glm-4 等模型的 tokenizer。
 */
public class TokenCounter {

    private static final Logger log = LoggerFactory.getLogger(TokenCounter.class);

    /** cl100k_base 与 MiniMax 分词最贴近 */
    private static final EncodingRegistry REGISTRY = Encodings.newDefaultEncodingRegistry();
    private static final Encoding ENCODER = REGISTRY.getEncoding(EncodingType.CL100K_BASE);

    /**
     * 本地近似计算 token，用于 RAG 分块判断。
     *
     * @param text 待计数的文本
     * @return token 数量
     */
    public static int count(String text) {
        if (text == null || text.isBlank()) {
            return 0;
        }

        try {
            return ENCODER.encode(text).size();
        } catch (Exception e) {
            log.warn("jtokkit 计算失败，使用估算: {}", e.getMessage());
            return estimate(text);
        }
    }

    /**
     * 估算 token 数量（当 jtokkit 不可用时的降级方案）。
     * 中文约 1 token ≈ 1.5 字符，英文约 1 token ≈ 4 字符。
     */
    private static int estimate(String text) {
        long chineseChars = text.chars().filter(c -> c > 0x4E00 && c < 0x9FA5).count();
        long otherChars = text.length() - chineseChars;
        return (int) Math.ceil(chineseChars / 1.5 + otherChars / 4.0);
    }
}
