package com.gzgs.health.security;

import com.gzgs.health.user.entity.User;
import com.gzgs.health.user.mapper.UserMapper;
import io.jsonwebtoken.Claims;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Component;
import org.springframework.web.servlet.HandlerInterceptor;

import javax.servlet.http.HttpServletRequest;
import javax.servlet.http.HttpServletResponse;
import java.nio.charset.StandardCharsets;

@Component
public class JwtInterceptor implements HandlerInterceptor {
    private final JwtUtil jwtUtil;
    private final UserMapper userMapper;

    public JwtInterceptor(JwtUtil jwtUtil, UserMapper userMapper) {
        this.jwtUtil = jwtUtil;
        this.userMapper = userMapper;
    }

    @Override
    public boolean preHandle(HttpServletRequest request, HttpServletResponse response, Object handler) throws Exception {
        if ("OPTIONS".equalsIgnoreCase(request.getMethod())) {
            return true;
        }
        String authorization = request.getHeader("Authorization");
        if (authorization == null || !authorization.startsWith("Bearer ")) {
            writeError(response, 401, "请先登录");
            return false;
        }
        Claims claims;
        Long userId;
        try {
            claims = jwtUtil.parseToken(authorization.substring(7));
            userId = Long.valueOf(claims.getSubject());
        } catch (Exception exception) {
            UserContext.clear();
            writeError(response, 401, "登录状态已失效");
            return false;
        }
        // 令牌本身有效并不代表账号仍然可用：账号被删除或停用后，旧令牌必须立即失效。
        User user = userMapper.selectById(userId);
        if (user == null) {
            writeError(response, 401, "登录状态已失效，请重新登录");
            return false;
        }
        if (user.getStatus() == null || user.getStatus() != 1) {
            writeError(response, 401, "账号已被停用，请重新登录");
            return false;
        }
        Integer tokenVersion = claims.get("ver", Integer.class);
        int currentVersion = user.getTokenVersion() == null ? 0 : user.getTokenVersion();
        if (tokenVersion == null || tokenVersion != currentVersion) {
            writeError(response, 401, "登录状态已失效，请重新登录");
            return false;
        }
        String role = user.getRole();
        if (request.getRequestURI().contains("/api/user/admin/") && !"ADMIN".equals(role)) {
            writeError(response, 403, "无权访问管理员功能");
            return false;
        }
        UserContext.set(userId, role);
        return true;
    }

    @Override
    public void afterCompletion(HttpServletRequest request, HttpServletResponse response, Object handler, Exception exception) {
        UserContext.clear();
    }

    private void writeError(HttpServletResponse response, int status, String message) throws Exception {
        response.setStatus(status);
        response.setCharacterEncoding(StandardCharsets.UTF_8.name());
        response.setContentType(MediaType.APPLICATION_JSON_VALUE);
        response.getWriter().write("{\"code\":" + status + ",\"message\":\"" + message + "\",\"data\":null}");
    }
}
