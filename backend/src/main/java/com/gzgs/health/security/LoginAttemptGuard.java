package com.gzgs.health.security;

import com.gzgs.health.common.BusinessException;
import org.springframework.stereotype.Component;

import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.LongSupplier;

/**
 * 单实例登录失败限流。shortcut: 仅适用于当前单体部署，扩展到多实例时改用共享存储。
 */
@Component
public class LoginAttemptGuard {
    private static final int DEFAULT_MAX_ATTEMPTS = 5;
    private static final long DEFAULT_WINDOW_MILLIS = 5L * 60L * 1000L;
    private static final int MAX_TRACKED_KEYS = 2048;

    private final Map<String, Window> windows = new ConcurrentHashMap<String, Window>();
    private final LongSupplier clock;
    private final int maxAttempts;
    private final long windowMillis;

    public LoginAttemptGuard() {
        this(System::currentTimeMillis, DEFAULT_MAX_ATTEMPTS, DEFAULT_WINDOW_MILLIS);
    }

    LoginAttemptGuard(LongSupplier clock, int maxAttempts, long windowMillis) {
        this.clock = clock;
        this.maxAttempts = maxAttempts;
        this.windowMillis = windowMillis;
    }

    public void checkAllowed(String key) {
        long now = clock.getAsLong();
        Window current = windows.get(key);
        if (current == null) return;
        if (current.expiresAt <= now) {
            windows.remove(key, current);
            return;
        }
        if (current.failures >= maxAttempts) {
            throw new BusinessException(429, "登录尝试过于频繁，请5分钟后重试");
        }
    }

    public void onFailure(String key) {
        long now = clock.getAsLong();
        if (windows.size() >= MAX_TRACKED_KEYS) purge(now);
        windows.compute(key, (ignored, current) -> {
            if (current == null || current.expiresAt <= now) {
                return new Window(1, now + windowMillis);
            }
            return new Window(current.failures + 1, current.expiresAt);
        });
    }

    public void onSuccess(String key) {
        windows.remove(key);
    }

    private void purge(long now) {
        windows.entrySet().removeIf(entry -> entry.getValue().expiresAt <= now);
        while (windows.size() >= MAX_TRACKED_KEYS) {
            String oldestKey = null;
            long earliest = Long.MAX_VALUE;
            for (Map.Entry<String, Window> entry : windows.entrySet()) {
                if (entry.getValue().expiresAt < earliest) {
                    earliest = entry.getValue().expiresAt;
                    oldestKey = entry.getKey();
                }
            }
            if (oldestKey == null) return;
            windows.remove(oldestKey);
        }
    }

    private static final class Window {
        private final int failures;
        private final long expiresAt;

        private Window(int failures, long expiresAt) {
            this.failures = failures;
            this.expiresAt = expiresAt;
        }
    }
}
