package com.gzgs.health.security;

import com.gzgs.health.common.BusinessException;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

class LoginAttemptGuardTest {
    @Test
    void shouldBlockAfterMaxFailuresAndClearOnSuccess() {
        long[] now = {1000L};
        LoginAttemptGuard guard = new LoginAttemptGuard(() -> now[0], 2, 60000L);
        guard.onFailure("client");
        guard.onFailure("client");
        BusinessException blocked = assertThrows(BusinessException.class, () -> guard.checkAllowed("client"));
        assertEquals(429, blocked.getCode());

        guard.onSuccess("client");
        guard.checkAllowed("client");
    }

    @Test
    void shouldResetAfterWindowExpires() {
        long[] now = {1000L};
        LoginAttemptGuard guard = new LoginAttemptGuard(() -> now[0], 1, 5000L);
        guard.onFailure("client");
        now[0] = 7000L;
        guard.checkAllowed("client");
    }
}
