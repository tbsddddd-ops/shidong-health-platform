package com.gzgs.health.security;

import com.gzgs.health.user.entity.User;
import com.gzgs.health.user.mapper.UserMapper;
import io.jsonwebtoken.Claims;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class JwtInterceptorTest {
    @Mock private JwtUtil jwtUtil;
    @Mock private UserMapper userMapper;
    private JwtInterceptor interceptor;

    @BeforeEach
    void setUp() {
        interceptor = new JwtInterceptor(jwtUtil, userMapper);
    }

    private MockHttpServletRequest requestWithToken(String uri, String token) {
        MockHttpServletRequest request = new MockHttpServletRequest("GET", uri);
        request.addHeader("Authorization", "Bearer " + token);
        return request;
    }

    private User storedUser(Long id, String role, int status) {
        User user = new User();
        user.setId(id);
        user.setRole(role);
        user.setStatus(status);
        user.setTokenVersion(0);
        return user;
    }

    @Test
    void shouldRejectMissingToken() throws Exception {
        MockHttpServletResponse response = new MockHttpServletResponse();
        assertFalse(interceptor.preHandle(new MockHttpServletRequest("GET", "/api/user/me"), response, new Object()));
        assertEquals(401, response.getStatus());
    }

    @Test
    void shouldRejectExpiredToken() throws Exception {
        MockHttpServletRequest request = requestWithToken("/api/user/me", "invalid");
        when(jwtUtil.parseToken("invalid")).thenThrow(new IllegalArgumentException("expired"));
        MockHttpServletResponse response = new MockHttpServletResponse();
        assertFalse(interceptor.preHandle(request, response, new Object()));
        assertEquals(401, response.getStatus());
    }

    @Test
    void shouldRejectTokenOfDeletedUser() throws Exception {
        MockHttpServletRequest request = requestWithToken("/api/user/dashboard", "ghost-token");
        Claims claims = mock(Claims.class);
        when(claims.getSubject()).thenReturn("9");
        when(jwtUtil.parseToken("ghost-token")).thenReturn(claims);
        when(userMapper.selectById(9L)).thenReturn(null);
        MockHttpServletResponse response = new MockHttpServletResponse();
        assertFalse(interceptor.preHandle(request, response, new Object()));
        assertEquals(401, response.getStatus());
        assertTrue(response.getContentAsString().contains("请重新登录"));
    }

    @Test
    void shouldRejectTokenOfDisabledUser() throws Exception {
        MockHttpServletRequest request = requestWithToken("/api/user/dashboard", "disabled-token");
        Claims claims = mock(Claims.class);
        when(claims.getSubject()).thenReturn("5");
        when(jwtUtil.parseToken("disabled-token")).thenReturn(claims);
        when(userMapper.selectById(5L)).thenReturn(storedUser(5L, "USER", 0));
        MockHttpServletResponse response = new MockHttpServletResponse();
        assertFalse(interceptor.preHandle(request, response, new Object()));
        assertEquals(401, response.getStatus());
        assertTrue(response.getContentAsString().contains("停用"));
    }

    @Test
    void shouldRejectUserForAdminEndpoint() throws Exception {
        MockHttpServletRequest request = requestWithToken("/api/user/admin/users", "token");
        Claims claims = mock(Claims.class);
        when(claims.getSubject()).thenReturn("2");
        when(jwtUtil.parseToken("token")).thenReturn(claims);
        when(userMapper.selectById(2L)).thenReturn(storedUser(2L, "USER", 1));
        when(claims.get("ver", Integer.class)).thenReturn(0);
        MockHttpServletResponse response = new MockHttpServletResponse();
        assertFalse(interceptor.preHandle(request, response, new Object()));
        assertEquals(403, response.getStatus());
    }

    @Test
    void shouldAllowAdministrator() throws Exception {
        MockHttpServletRequest request = requestWithToken("/api/user/admin/posts", "admin-token");
        Claims claims = mock(Claims.class);
        when(claims.getSubject()).thenReturn("1");
        when(jwtUtil.parseToken("admin-token")).thenReturn(claims);
        when(userMapper.selectById(1L)).thenReturn(storedUser(1L, "ADMIN", 1));
        when(claims.get("ver", Integer.class)).thenReturn(0);
        assertTrue(interceptor.preHandle(request, new MockHttpServletResponse(), new Object()));
    }

    @Test
    void shouldRejectTokenAfterPasswordResetVersionChange() throws Exception {
        MockHttpServletRequest request = requestWithToken("/api/user/me", "old-token");
        Claims claims = mock(Claims.class);
        when(claims.getSubject()).thenReturn("8");
        when(claims.get("ver", Integer.class)).thenReturn(0);
        when(jwtUtil.parseToken("old-token")).thenReturn(claims);
        User user = storedUser(8L, "USER", 1);
        user.setTokenVersion(1);
        when(userMapper.selectById(8L)).thenReturn(user);
        MockHttpServletResponse response = new MockHttpServletResponse();
        assertFalse(interceptor.preHandle(request, response, new Object()));
        assertEquals(401, response.getStatus());
    }
}
