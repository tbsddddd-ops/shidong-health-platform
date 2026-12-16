package com.gzgs.health.recommendation.rag;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.gzgs.health.recommendation.service.AiQuotaService;
import com.gzgs.health.security.UserContext;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import java.io.BufferedReader;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * 生成层：调用大语言模型 API。地址、密钥与模型名均通过配置或环境变量提供，
 * 未配置或调用失败时返回 null，由上层改用本地模板生成可溯源解释，保证系统离线可用。
 */
@Component
public class LlmClient {
    private static final Logger LOGGER = LoggerFactory.getLogger(LlmClient.class);
    private static final ObjectMapper MAPPER = new ObjectMapper();
    private static final int MAX_RESPONSE_CHARS = 2000;

    private final String baseUrl;
    private final String apiKey;
    private final String model;
    private final int timeoutMs;
    private final String visionModel;
    private final int visionTimeoutMs;
    private final AiQuotaService aiQuotaService;

    /** 只配置文本生成层的构造方式，供单元测试与无视觉需求场景使用。 */
    public LlmClient(String baseUrl, String apiKey, String model, int timeoutMs) {
        this(baseUrl, apiKey, model, timeoutMs, "", 30000, null, true);
    }

    @Autowired
    public LlmClient(@Value("${rag.llm.base-url:}") String baseUrl,
                     @Value("${rag.llm.api-key:}") String apiKey,
                     @Value("${rag.llm.model:}") String model,
                     @Value("${rag.llm.timeout-ms:8000}") int timeoutMs,
                     @Value("${rag.llm.vision-model:}") String visionModel,
                     @Value("${rag.llm.vision-timeout-ms:30000}") int visionTimeoutMs,
                     AiQuotaService aiQuotaService) {
        this(baseUrl, apiKey, model, timeoutMs, visionModel, visionTimeoutMs, aiQuotaService, false);
    }

    private LlmClient(String baseUrl, String apiKey, String model, int timeoutMs,
                      String visionModel, int visionTimeoutMs, AiQuotaService aiQuotaService, boolean testConstructor) {
        this.baseUrl = baseUrl == null ? "" : baseUrl.trim();
        this.apiKey = apiKey == null ? "" : apiKey.trim();
        this.model = model == null || model.trim().isEmpty() ? "default" : model.trim();
        this.timeoutMs = timeoutMs <= 0 ? 8000 : timeoutMs;
        String configuredVisionModel = visionModel == null ? "" : visionModel.trim();
        this.visionModel = configuredVisionModel.isEmpty() ? this.model : configuredVisionModel;
        this.visionTimeoutMs = visionTimeoutMs <= 0 ? 30000 : visionTimeoutMs;
        this.aiQuotaService = aiQuotaService;
    }

    public boolean available() {
        return !baseUrl.isEmpty() && !apiKey.isEmpty();
    }

    /** 当前视觉识别使用的模型名，用于接口回显与排查配置问题。 */
    public String visionModel() {
        return visionModel;
    }

    public String chat(String systemPrompt, String userPrompt) {
        if (!available()) {
            return null;
        }
        return send(payload(systemPrompt, userPrompt), timeoutMs, "大语言模型", model, systemPrompt, userPrompt);
    }

    /**
     * 视觉识别：图片以 data URL 形式随用户提示一起提交，需要模型本身支持图像输入。
     * 未配置、图片为空或调用失败时返回 null，由上层降级为本地可用路径。
     */
    public String vision(String systemPrompt, String userPrompt, String imageBase64, String mediaType) {
        if (!available() || imageBase64 == null || imageBase64.trim().isEmpty()) {
            return null;
        }
        String type = mediaType == null || mediaType.trim().isEmpty() ? "image/jpeg" : mediaType.trim();
        return send(visionPayload(systemPrompt, userPrompt, imageBase64.trim(), type), visionTimeoutMs,
                "视觉识别", visionModel, systemPrompt, userPrompt);
    }

    private String send(Map<String, Object> requestPayload, int timeout, String label,
                        String modelName, String systemPrompt, String userPrompt) {
        HttpURLConnection connection = null;
        AiQuotaService.Lease temporaryLease = null;
        try {
            AiQuotaService.Context quota = aiQuotaService == null ? null : aiQuotaService.current();
            if (aiQuotaService != null && quota == null && UserContext.getUserId() != null) {
                temporaryLease = aiQuotaService.begin(UserContext.getUserId(), label);
                quota = aiQuotaService.current();
            }
            if (quota != null && !quota.isAllowed()) return null;
            URL url = new URL(endpoint());
            connection = (HttpURLConnection) url.openConnection();
            connection.setRequestMethod("POST");
            connection.setConnectTimeout(timeout);
            connection.setReadTimeout(timeout);
            connection.setDoOutput(true);
            connection.setRequestProperty("Content-Type", "application/json; charset=utf-8");
            connection.setRequestProperty("Authorization", "Bearer " + apiKey);

            byte[] body = MAPPER.writeValueAsBytes(requestPayload);
            try (OutputStream output = connection.getOutputStream()) {
                output.write(body);
            }
            int status = connection.getResponseCode();
            InputStream stream = status >= 200 && status < 300 ? connection.getInputStream() : connection.getErrorStream();
            String response = read(stream);
            if (status < 200 || status >= 300) {
                LOGGER.warn("{}接口返回状态码 {}：{}", label, status, truncate(response));
                return null;
            }
            JsonNode root = MAPPER.readTree(response);
            JsonNode content = root.path("choices").path(0).path("message").path("content");
            if (quota != null) {
                int promptTokens = root.path("usage").path("prompt_tokens").asInt(0);
                int completionTokens = root.path("usage").path("completion_tokens").asInt(0);
                if (promptTokens <= 0) promptTokens = Math.max(1, (systemPrompt.length() + userPrompt.length()) / 4);
                if (completionTokens <= 0) completionTokens = Math.max(1, response.length() / 4);
                aiQuotaService.recordModelTokens(quota, modelName, promptTokens, completionTokens);
            }
            String text = content.isMissingNode() || content.isNull() ? null : content.asText();
            return text == null || text.trim().isEmpty() ? null : text.trim();
        } catch (Exception exception) {
            LOGGER.warn("{}接口调用失败：{}", label, exception.getMessage());
            return null;
        } finally {
            if (connection != null) {
                connection.disconnect();
            }
            if (temporaryLease != null) temporaryLease.close();
        }
    }

    private String endpoint() {
        String base = baseUrl.endsWith("/") ? baseUrl.substring(0, baseUrl.length() - 1) : baseUrl;
        return base.endsWith("/chat/completions") ? base : base + "/chat/completions";
    }

    private Map<String, Object> payload(String systemPrompt, String userPrompt) {
        List<Map<String, Object>> messages = new ArrayList<Map<String, Object>>();
        messages.add(message("system", systemPrompt));
        messages.add(message("user", userPrompt));
        return payload(model, messages);
    }

    private Map<String, Object> visionPayload(String systemPrompt, String userPrompt,
                                              String imageBase64, String mediaType) {
        Map<String, Object> imageUrl = new LinkedHashMap<String, Object>();
        imageUrl.put("url", "data:" + mediaType + ";base64," + imageBase64);
        Map<String, Object> imagePart = new LinkedHashMap<String, Object>();
        imagePart.put("type", "image_url");
        imagePart.put("image_url", imageUrl);

        List<Map<String, Object>> content = new ArrayList<Map<String, Object>>();
        Map<String, Object> textPart = new LinkedHashMap<String, Object>();
        textPart.put("type", "text");
        textPart.put("text", userPrompt);
        content.add(textPart);
        content.add(imagePart);
        Map<String, Object> userMessage = new LinkedHashMap<String, Object>();
        userMessage.put("role", "user");
        userMessage.put("content", content);

        List<Map<String, Object>> messages = new ArrayList<Map<String, Object>>();
        messages.add(message("system", systemPrompt));
        messages.add(userMessage);
        return payload(visionModel, messages);
    }

    private Map<String, Object> payload(String modelName, List<Map<String, Object>> messages) {
        Map<String, Object> payload = new LinkedHashMap<String, Object>();
        payload.put("model", modelName);
        payload.put("messages", messages);
        payload.put("temperature", 0.3);
        payload.put("stream", false);
        return payload;
    }

    private Map<String, Object> message(String role, String content) {
        Map<String, Object> message = new LinkedHashMap<String, Object>();
        message.put("role", role);
        message.put("content", content);
        return message;
    }

    private String read(InputStream stream) throws Exception {
        if (stream == null) {
            return "";
        }
        StringBuilder builder = new StringBuilder();
        try (BufferedReader reader = new BufferedReader(new InputStreamReader(stream, StandardCharsets.UTF_8))) {
            String line = reader.readLine();
            while (line != null) {
                builder.append(line);
                line = reader.readLine();
            }
        }
        return builder.toString();
    }

    private static String truncate(String value) {
        if (value == null) {
            return "";
        }
        return value.length() <= 500 ? value : value.substring(0, 500);
    }
}
