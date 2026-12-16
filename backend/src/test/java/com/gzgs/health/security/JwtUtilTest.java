package com.gzgs.health.security;

import com.gzgs.health.user.entity.User;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

class JwtUtilTest {
    @Test
    void shouldRejectWeakSecret() {
        assertThrows(IllegalArgumentException.class, () -> new JwtUtil("short", 24));
    }

    @Test
    void shouldGenerateAndParseToken() {
        JwtUtil jwt = new JwtUtil("a-random-test-secret-with-at-least-32-bytes", 24);
        User user = new User();
        user.setId(7L);
        user.setUsername("health_user");
        user.setRole("USER");
        user.setTokenVersion(2);

        String token = jwt.generateToken(user);

        assertEquals(7L, jwt.getUserId(token));
        assertEquals("USER", jwt.getRole(token));
        assertEquals(2, jwt.getTokenVersion(token));
    }
}
