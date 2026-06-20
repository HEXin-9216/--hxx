package com.example.enterprisedocumentstorageandsharingplatform.service;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;

/**
 * 通义千问 AI 服务（DashScope API）
 * 支持文档摘要和关键词提取
 */
@Service
@Slf4j
public class AIService {

    @Value("${app.ai.enabled:false}")
    private boolean enabled;

    @Value("${app.ai.api-key:}")
    private String apiKey;

    @Value("${app.ai.base-url:https://dashscope.aliyuncs.com/compatible-mode/v1}")
    private String baseUrl;

    @Value("${app.ai.model:qwen-plus}")
    private String model;

    @Value("${app.ai.max-tokens:1000}")
    private int maxTokens;

    @Value("${app.ai.timeout:60}")
    private int timeout;

    private final HttpClient httpClient;
    private final ObjectMapper objectMapper;

    public AIService() {
        this.httpClient = HttpClient.newBuilder()
                .connectTimeout(Duration.ofSeconds(30))
                .build();
        this.objectMapper = new ObjectMapper();
    }

    /**
     * AI 总结结果
     */
    public static class SummaryResult {
        private String summary;
        private String keywords;

        public SummaryResult(String summary, String keywords) {
            this.summary = summary;
            this.keywords = keywords;
        }

        public String getSummary() { return summary; }
        public String getKeywords() { return keywords; }
    }

    /**
     * 对文档内容进行 AI 总结和关键词提取
     *
     * @param content 文档文本内容（纯文字）
     * @return 总结结果
     */
    public SummaryResult summarize(String content) throws IOException, InterruptedException {
        if (!enabled || apiKey == null || apiKey.isBlank()) {
            throw new IOException("AI 功能未启用或未配置 API Key");
        }

        // 截取前 6000 个字符（控制 token 消耗）
        String truncated = content.length() > 6000 ? content.substring(0, 6000) : content;

        String systemPrompt = "你是一个专业的文档分析助手。用户会提供一段文档内容，请你完成以下任务：\n" +
                "1. 用 2-3 句话概括文档的核心内容（简洁明了）\n" +
                "2. 提取 3-5 个关键词，用顿号分隔\n" +
                "请严格按以下 JSON 格式返回，不要添加任何额外文字：\n" +
                "{\"summary\":\"这里是摘要\",\"keywords\":\"关键词1、关键词2、关键词3\"}";

        String body = """
            {
                "model": "%s",
                "messages": [
                    {"role": "system", "content": "%s"},
                    {"role": "user", "content": "%s"}
                ],
                "max_tokens": %d,
                "temperature": 0.3
            }
            """.formatted(
                    model,
                    systemPrompt.replace("\"", "\\\"").replace("\n", "\\n"),
                    truncated.replace("\\", "\\\\").replace("\"", "\\\"").replace("\n", "\\n"),
                    maxTokens
            );

        HttpRequest request = HttpRequest.newBuilder()
                .uri(URI.create(baseUrl + "/chat/completions"))
                .header("Content-Type", "application/json")
                .header("Authorization", "Bearer " + apiKey)
                .timeout(Duration.ofSeconds(timeout))
                .POST(HttpRequest.BodyPublishers.ofString(body))
                .build();

        HttpResponse<String> response = httpClient.send(request, HttpResponse.BodyHandlers.ofString());

        if (response.statusCode() != 200) {
            log.error("AI API 调用失败: HTTP {} - {}", response.statusCode(), response.body());
            throw new IOException("AI 服务调用失败（HTTP " + response.statusCode() + "）：" + response.body());
        }

        JsonNode root = objectMapper.readTree(response.body());
        String reply = root.path("choices")
                .path(0)
                .path("message")
                .path("content")
                .asText();

        // 解析 JSON 返回
        try {
            JsonNode resultNode = objectMapper.readTree(reply);
            String summary = resultNode.path("summary").asText("无法生成摘要");
            String keywords = resultNode.path("keywords").asText("无法提取关键词");
            return new SummaryResult(summary, keywords);
        } catch (Exception e) {
            log.warn("AI 返回格式解析失败，原始内容: {}", reply);
            throw new IOException("AI 返回格式异常，请稍后重试");
        }
    }
}
