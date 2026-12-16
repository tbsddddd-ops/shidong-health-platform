package com.gzgs.health.common;

import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;

import java.util.Collections;
import java.util.List;

public final class JsonUtils {
    private static final ObjectMapper OBJECT_MAPPER = new ObjectMapper();

    private JsonUtils() {
    }

    public static String toJson(Object value) {
        if (value == null) {
            return null;
        }
        try {
            return OBJECT_MAPPER.writeValueAsString(value);
        } catch (Exception exception) {
            throw new BusinessException("JSON数据写入失败");
        }
    }

    public static List<String> toStringList(String json, List<String> defaultValue) {
        if (json == null || json.trim().isEmpty()) {
            return defaultValue;
        }
        try {
            return OBJECT_MAPPER.readValue(json, new TypeReference<List<String>>() { });
        } catch (Exception exception) {
            return defaultValue;
        }
    }

    public static <T> T read(String json, TypeReference<T> type, T defaultValue) {
        if (json == null || json.trim().isEmpty()) {
            return defaultValue;
        }
        try {
            return OBJECT_MAPPER.readValue(json, type);
        } catch (Exception exception) {
            return defaultValue;
        }
    }
}
