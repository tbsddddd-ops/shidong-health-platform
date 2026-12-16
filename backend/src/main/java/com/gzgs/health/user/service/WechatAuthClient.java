package com.gzgs.health.user.service;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.gzgs.health.common.BusinessException;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import java.io.BufferedReader;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.net.HttpURLConnection;
import java.net.URL;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;

@Component
public class WechatAuthClient {
    private static final ObjectMapper MAPPER = new ObjectMapper();
    private final String appId;
    private final String appSecret;
    private final String endpoint;
    private final int timeoutMs;

    public WechatAuthClient(@Value("${wechat.mini.app-id:}") String appId,
                            @Value("${wechat.mini.app-secret:}") String appSecret,
                            @Value("${wechat.mini.jscode2session-url:https://api.weixin.qq.com/sns/jscode2session}") String endpoint,
                            @Value("${wechat.mini.timeout-ms:5000}") int timeoutMs) {
        this.appId = appId == null ? "" : appId.trim();
        this.appSecret = appSecret == null ? "" : appSecret.trim();
        this.endpoint = endpoint == null ? "" : endpoint.trim();
        this.timeoutMs = timeoutMs <= 0 ? 5000 : timeoutMs;
    }

    public Session exchange(String code) {
        if (appId.isEmpty() || appSecret.isEmpty() || endpoint.isEmpty()) {
            throw new BusinessException(503, "微信一键登录尚未配置");
        }
        HttpURLConnection connection = null;
        try {
            String url = endpoint + "?appid=" + encode(appId) + "&secret=" + encode(appSecret)
                    + "&js_code=" + encode(code) + "&grant_type=authorization_code";
            connection = (HttpURLConnection) new URL(url).openConnection();
            connection.setRequestMethod("GET");
            connection.setConnectTimeout(timeoutMs);
            connection.setReadTimeout(timeoutMs);
            int status = connection.getResponseCode();
            String body = read(status >= 200 && status < 300 ? connection.getInputStream() : connection.getErrorStream());
            JsonNode root = MAPPER.readTree(body);
            if (root.has("errcode") && root.path("errcode").asInt() != 0) {
                throw new BusinessException(400, "微信登录凭证无效，请重试");
            }
            String openid = root.path("openid").asText("");
            if (openid.isEmpty()) throw new BusinessException(502, "微信登录服务返回异常");
            return new Session(openid, root.path("unionid").asText(null));
        } catch (BusinessException exception) {
            throw exception;
        } catch (Exception exception) {
            throw new BusinessException(502, "微信登录服务暂时不可用");
        } finally {
            if (connection != null) connection.disconnect();
        }
    }

    private String encode(String value) throws Exception {
        return URLEncoder.encode(value, StandardCharsets.UTF_8.name());
    }

    private String read(InputStream stream) throws Exception {
        if (stream == null) return "";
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

    public static class Session {
        private final String openid;
        private final String unionid;

        public Session(String openid, String unionid) {
            this.openid = openid;
            this.unionid = unionid;
        }

        public String getOpenid() { return openid; }
        public String getUnionid() { return unionid; }
    }
}
