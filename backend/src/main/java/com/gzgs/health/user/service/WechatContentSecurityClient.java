package com.gzgs.health.user.service;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.gzgs.health.common.BusinessException;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import java.io.BufferedReader;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.util.LinkedHashMap;
import java.util.Map;

@Component
public class WechatContentSecurityClient {
    private static final ObjectMapper MAPPER = new ObjectMapper();
    private final String appId;
    private final String appSecret;
    private final boolean required;
    private final int timeoutMs;
    private String accessToken;
    private long expiresAt;

    public WechatContentSecurityClient(@Value("${wechat.mini.app-id:}") String appId,
                                       @Value("${wechat.mini.app-secret:}") String appSecret,
                                       @Value("${community.security-required:false}") boolean required,
                                       @Value("${wechat.mini.timeout-ms:5000}") int timeoutMs) {
        this.appId = appId == null ? "" : appId.trim();
        this.appSecret = appSecret == null ? "" : appSecret.trim();
        this.required = required;
        this.timeoutMs = timeoutMs <= 0 ? 5000 : timeoutMs;
    }

    public boolean isRequired() { return required; }

    public boolean checkText(String openid, String content) {
        if (appId.isEmpty() || appSecret.isEmpty()) {
            if (required) throw new BusinessException(503, "内容安全服务尚未配置");
            return true;
        }
        if (openid == null || openid.trim().isEmpty()) {
            if (required) throw new BusinessException("请先使用微信登录后再发布或评论");
            return true;
        }
        try {
            Map<String, Object> payload = new LinkedHashMap<String, Object>();
            payload.put("content", content);
            payload.put("version", 2);
            payload.put("scene", 2);
            payload.put("openid", openid);
            JsonNode root = post("https://api.weixin.qq.com/wxa/msg_sec_check?access_token=" + encode(accessToken()), payload);
            if (root.path("errcode").asInt(0) != 0) throw new BusinessException(503, "内容安全检测失败，请稍后再试");
            String suggest = root.path("result").path("suggest").asText("");
            return "pass".equalsIgnoreCase(suggest);
        } catch (BusinessException exception) {
            throw exception;
        } catch (Exception exception) {
            if (required) throw new BusinessException(503, "内容安全检测暂不可用，请稍后再试");
            return true;
        }
    }

    private synchronized String accessToken() throws Exception {
        if (accessToken != null && System.currentTimeMillis() < expiresAt) return accessToken;
        String url = "https://api.weixin.qq.com/cgi-bin/token?grant_type=client_credential&appid="
                + encode(appId) + "&secret=" + encode(appSecret);
        JsonNode root = get(url);
        String token = root.path("access_token").asText("");
        if (token.isEmpty()) throw new IllegalStateException("微信 access_token 获取失败");
        accessToken = token;
        expiresAt = System.currentTimeMillis() + Math.max(60, root.path("expires_in").asInt(7200) - 120) * 1000L;
        return accessToken;
    }

    private JsonNode get(String url) throws Exception {
        HttpURLConnection connection = (HttpURLConnection) new URL(url).openConnection();
        try {
            connection.setRequestMethod("GET");
            connection.setConnectTimeout(timeoutMs);
            connection.setReadTimeout(timeoutMs);
            return MAPPER.readTree(read(connection.getInputStream()));
        } finally {
            connection.disconnect();
        }
    }

    private JsonNode post(String url, Map<String, Object> body) throws Exception {
        HttpURLConnection connection = (HttpURLConnection) new URL(url).openConnection();
        try {
            connection.setRequestMethod("POST");
            connection.setConnectTimeout(timeoutMs);
            connection.setReadTimeout(timeoutMs);
            connection.setDoOutput(true);
            connection.setRequestProperty("Content-Type", "application/json; charset=utf-8");
            try (OutputStream output = connection.getOutputStream()) {
                output.write(MAPPER.writeValueAsBytes(body));
            }
            return MAPPER.readTree(read(connection.getInputStream()));
        } finally {
            connection.disconnect();
        }
    }

    private String read(InputStream stream) throws Exception {
        StringBuilder builder = new StringBuilder();
        try (BufferedReader reader = new BufferedReader(new InputStreamReader(stream, StandardCharsets.UTF_8))) {
            String line = reader.readLine();
            while (line != null) { builder.append(line); line = reader.readLine(); }
        }
        return builder.toString();
    }

    private String encode(String value) throws Exception {
        return URLEncoder.encode(value, StandardCharsets.UTF_8.name());
    }
}
