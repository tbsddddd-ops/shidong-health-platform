package com.gzgs.health.user.service;

import com.baomidou.mybatisplus.core.conditions.Wrapper;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.gzgs.health.security.JwtUtil;
import com.gzgs.health.user.entity.User;
import com.gzgs.health.user.entity.UserRequests;
import com.gzgs.health.user.mapper.UserMapper;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.security.crypto.password.PasswordEncoder;

import java.util.Map;
import java.util.Arrays;
import java.time.LocalDate;
import java.math.BigDecimal;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class UserServiceTest {
    @Mock private UserMapper userMapper;
    @Mock private PasswordEncoder passwordEncoder;
    @Mock private JwtUtil jwtUtil;
    private UserService userService;

    @BeforeEach
    void setUp() { userService = new UserService(userMapper, passwordEncoder, jwtUtil); }

    @Test
    void shouldRegisterNormalUserWithFixedGoalAndRole() {
        when(userMapper.selectOne(any(Wrapper.class))).thenReturn(null);
        when(passwordEncoder.encode("secret12")).thenReturn("encoded-password");
        UserRequests.RegisterRequest request = new UserRequests.RegisterRequest();
        request.setUsername("health_user"); request.setNickname("健康用户"); request.setPassword("secret12");

        User user = userService.register(request);
        ArgumentCaptor<User> captor = ArgumentCaptor.forClass(User.class);
        verify(userMapper).insert(captor.capture());
        assertEquals("health_user", user.getUsername());
        assertEquals("健康用户", user.getNickname());
        assertEquals("USER", user.getRole());
        assertEquals("维持", user.getFitnessGoal());
        assertEquals("[]", user.getDietaryPreferences());
        assertEquals("encoded-password", captor.getValue().getPassword());
    }

    @Test
    void shouldLoginAndReturnTokenAndUser() {
        User user = new User();
        user.setId(7L); user.setUsername("health_user"); user.setPassword("encoded-password"); user.setStatus(1); user.setRole("USER");
        when(userMapper.selectOne(any(Wrapper.class))).thenReturn(user);
        when(passwordEncoder.matches("secret12", "encoded-password")).thenReturn(true);
        when(jwtUtil.generateToken(user)).thenReturn("jwt-token");
        UserRequests.LoginRequest request = new UserRequests.LoginRequest();
        request.setUsername("health_user"); request.setPassword("secret12");

        Map<String, Object> result = userService.login(request);
        assertEquals("jwt-token", result.get("token"));
        assertNotNull(result.get("user"));
    }

    @Test
    void shouldRecordOneBodyMetricSnapshotPerDay() {
        User user = new User();
        user.setId(7L);
        user.setWeight(new BigDecimal("70.0"));
        user.setBodyFat(new BigDecimal("18.0"));
        user.setBodyMetricHistory("[]");
        when(userMapper.selectById(7L)).thenReturn(user);

        userService.recordDailyMetric(7L);
        ArgumentCaptor<User> captor = ArgumentCaptor.forClass(User.class);
        verify(userMapper).updateById(captor.capture());
        assertTrue(captor.getValue().getBodyMetricHistory().contains(LocalDate.now().toString()));
    }

    @Test
    void shouldClampAdminUserPageSize() {
        User user = new User();
        user.setId(7L);
        user.setUsername("health_user");
        user.setPassword("secret-hash");
        Page<User> page = new Page<User>(1, 50);
        page.setTotal(1);
        page.setRecords(Arrays.asList(user));
        when(userMapper.selectPage(any(Page.class), any(Wrapper.class))).thenReturn(page);

        Map<String, Object> result = userService.listUsersPage("health", 0, 999);

        assertEquals(1, result.get("page"));
        assertEquals(50, result.get("pageSize"));
        assertEquals(1L, result.get("total"));
        assertEquals(null, user.getPassword());
    }
}
