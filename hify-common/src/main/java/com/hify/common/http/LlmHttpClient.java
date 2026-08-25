package com.hify.common.http;

import com.hify.common.exception.BizException;
import com.hify.common.exception.ErrorCode;
import lombok.extern.slf4j.Slf4j;
import okhttp3.*;
import org.springframework.http.HttpStatusCode;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestTemplate;

import java.io.IOException;
import java.time.Duration;
import java.util.Map;
import java.util.concurrent.TimeUnit;

/**
 * LLM HTTP 客户端，统一封装普通请求和 SSE 流式请求。
 * <p>
 * 内部持有：
 * <ul>
 *   <li>RestTemplate（连接 5s，读 60s）—— 用于普通 POST 请求</li>
 *   <li>OkHttpClient（连接 5s，读 120s）—— 用于 SSE 流式请求</li>
 * </ul>
 */
@Slf4j
@Component
public class LlmHttpClient {

    private static final MediaType JSON_MEDIA_TYPE =
            MediaType.parse("application/json; charset=utf-8");

    private final RestTemplate restTemplate;
    private final OkHttpClient okHttpClient;

    public LlmHttpClient() {
        // RestTemplate：普通请求，连接超时 5s，读超时 60s
        SimpleClientHttpRequestFactory factory = new SimpleClientHttpRequestFactory();
        factory.setConnectTimeout(Duration.ofSeconds(5));
        factory.setReadTimeout(Duration.ofSeconds(60));
        this.restTemplate = new RestTemplate(factory);

        // OkHttpClient：流式请求，连接超时 5s，读超时 120s
        this.okHttpClient = new OkHttpClient.Builder()
                .connectTimeout(5, TimeUnit.SECONDS)
                .readTimeout(120, TimeUnit.SECONDS)
                .build();
    }

    // ===== 公开方法 =====

    /**
     * 普通 POST 请求，返回响应体字符串。
     *
     * @param url        请求地址
     * @param headers    请求头（key → value）
     * @param body       请求体（JSON 字符串）
     * @return 响应体
     */
    public String post(String url, Map<String, String> headers, String body) {
        long start = System.currentTimeMillis();
        HttpStatusCode statusCode = null;
        try {
            org.springframework.http.HttpEntity<String> entity =
                    new org.springframework.http.HttpEntity<>(body, toSpringHeaders(headers));
            var response = restTemplate.postForEntity(url, entity, String.class);
            statusCode = response.getStatusCode();
            String respBody = response.getBody();
            log.info("[LLM] POST {} -> {} ({}ms)", url, statusCode, elapsed(start));
            return respBody != null ? respBody : "";
        } catch (org.springframework.web.client.HttpClientErrorException e) {
            statusCode = e.getStatusCode();
            throw new BizException(httpStatusToErrorCode(statusCode.value()),
                    "LLM API 请求失败: " + e.getResponseBodyAsString());
        } catch (org.springframework.web.client.ResourceAccessException e) {
            // 网络层异常（连接超时、Socket 超时等）
            throw new BizException(ErrorCode.LLM_TIMEOUT,
                    "LLM 请求超时: " + url);
        } catch (org.springframework.web.client.RestClientException e) {
            throw new BizException(ErrorCode.LLM_SYSTEM_ERROR,
                    "LLM 请求异常: " + e.getMessage());
        }
    }

    /**
     * 普通 GET 请求，返回响应体字符串。
     *
     * @param url        请求地址
     * @param headers    请求头（key → value）
     * @return 响应体
     */
    public String get(String url, Map<String, String> headers) {
        long start = System.currentTimeMillis();
        HttpStatusCode statusCode = null;
        try {
            org.springframework.http.HttpEntity<String> entity =
                    new org.springframework.http.HttpEntity<>(null, toSpringHeaders(headers));
            var response = restTemplate.exchange(url, org.springframework.http.HttpMethod.GET, entity, String.class);
            statusCode = response.getStatusCode();
            String respBody = response.getBody();
            log.info("[LLM] GET {} -> {} ({}ms)", url, statusCode, elapsed(start));
            return respBody != null ? respBody : "";
        } catch (org.springframework.web.client.HttpClientErrorException e) {
            statusCode = e.getStatusCode();
            throw new BizException(httpStatusToErrorCode(statusCode.value()),
                    "LLM API 请求失败: " + e.getResponseBodyAsString());
        } catch (org.springframework.web.client.ResourceAccessException e) {
            throw new BizException(ErrorCode.LLM_TIMEOUT,
                    "LLM 请求超时: " + url);
        } catch (org.springframework.web.client.RestClientException e) {
            throw new BizException(ErrorCode.LLM_SYSTEM_ERROR,
                    "LLM 请求异常: " + e.getMessage());
        }
    }

    /**
     * SSE 流式 POST 请求，通过回调逐行返回。
     * 回调在内部线程（OkHttp 内部线程）执行，调用方需注意线程安全。
     *
     * @param url        请求地址
     * @param headers    请求头（key → value）
     * @param body       请求体（JSON 字符串）
     * @param callback   行数据回调（SSECallback.onLine 被调用多次，最后调用 onComplete 或 onError）
     */
    public void stream(String url, Map<String, String> headers, String body, SSECallback callback) {
        Request.Builder builder = new Request.Builder().url(url);
        headers.forEach(builder::addHeader);
        builder.addHeader("Content-Type", "application/json");
        builder.addHeader("Accept", "text/event-stream");

        Request request = builder
                .post(RequestBody.create(body, JSON_MEDIA_TYPE))
                .build();

        okHttpClient.newCall(request).enqueue(new Callback() {
            @Override
            public void onFailure(Call call, IOException e) {
                String msg = e.getMessage();
                BizException ex;
                if (msg != null && (msg.contains("timeout") || msg.contains("Timeout"))) {
                    ex = new BizException(ErrorCode.LLM_TIMEOUT,
                            "LLM 流式请求超时: " + url);
                } else {
                    ex = new BizException(ErrorCode.LLM_SYSTEM_ERROR,
                            "LLM 流式请求异常: " + e.getMessage());
                }
                log.error("[LLM] SSE onFailure {} -> {}", url, ex.getMessage());
                try {
                    callback.onError(ex);
                } catch (Exception ignored) {
                }
            }

            @Override
            public void onResponse(Call call, Response response) throws IOException {
                long start = System.currentTimeMillis();
                try {
                    if (!response.isSuccessful()) {
                        String respBody = response.body() != null ? response.body().string() : "";
                        int status = response.code();
                        log.warn("[LLM] SSE {} -> {} ({}ms)", url, status, elapsed(start));
                        callback.onError(new BizException(httpStatusToErrorCode(status),
                                "LLM SSE 请求失败: " + respBody));
                        return;
                    }

                    if (response.body() == null) {
                        callback.onError(new BizException(ErrorCode.LLM_SYSTEM_ERROR,
                                "LLM SSE 响应体为空"));
                        return;
                    }

                    int lineCount = 0;

                    // SSE 格式：data: {...}\n\n 或 data: {...}\n
                    try (okio.BufferedSource source = response.body().source()) {
                        String line;
                        while ((line = source.readUtf8Line()) != null) {

                            if (line.startsWith("data:")) {
                                String data = line.substring(5).trim();
                                if ("[DONE]".equals(data)) {
                                    break;
                                }
                                callback.onLine(data);
                                lineCount++;
                            }
                        }
                    }

                    log.info("[LLM] SSE {} -> 200 ({}ms, {} lines)",
                            url, elapsed(start), lineCount);
                    callback.onComplete();
                } catch (Exception e) {
                    callback.onError(new BizException(ErrorCode.LLM_SYSTEM_ERROR,
                            "LLM SSE 解析异常: " + e.getMessage()));
                }
            }
        });
    }

    // ===== 内部工具方法 =====

    private org.springframework.http.HttpHeaders toSpringHeaders(Map<String, String> headers) {
        org.springframework.http.HttpHeaders springHeaders = new org.springframework.http.HttpHeaders();
        if (headers != null) {
            headers.forEach(springHeaders::set);
        }
        return springHeaders;
    }

    private long elapsed(long start) {
        return System.currentTimeMillis() - start;
    }

    private static ErrorCode httpStatusToErrorCode(int status) {
        return switch (status) {
            case 401, 403 -> ErrorCode.LLM_AUTH_FAILED;
            case 429 -> ErrorCode.LLM_RATE_LIMITED;
            default -> ErrorCode.LLM_BUSINESS_ERROR;
        };
    }

    // ===== SSE 回调接口 =====

    /**
     * SSE 流式响应的回调接口。
     * <ul>
     *   <li>{@link #onLine(String)} 会按 data 行被调用多次</li>
     *   <li>{@link #onComplete()} 在流正常结束时调用</li>
     *   <li>{@link #onError(BizException)} 在流异常结束时调用</li>
     * </ul>
     */
    @FunctionalInterface
    public interface SSECallback {
        /** 接收到一行 data */
        void onLine(String data);
        /** 流正常结束 */
        default void onComplete() {}
        /** 流异常结束 */
        default void onError(BizException e) {}
    }
}
