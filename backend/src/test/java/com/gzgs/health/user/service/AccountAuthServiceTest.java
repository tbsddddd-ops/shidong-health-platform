package com.gzgs.health.user.service;

import com.baomidou.mybatisplus.core.conditions.Wrapper;
import com.gzgs.health.security.JwtUtil;
import com.gzgs.health.user.entity.User;
import com.gzgs.health.user.entity.UserRequests;
import com.gzgs.health.user.mapper.UserMapper;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.security.crypto.password.PasswordEncoder;

import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.mockito.Mockito.verifyNoInteractions;

class AccountAuthServiceTest {
    @Test
    void shouldCreateBoundWechatUserAndIssueToken() {
        UserMapper mapper = mock(UserMapper.class);
        PasswordEncoder encoder = mock(PasswordEncoder.class);
        JwtUtil jwtUtil = mock(JwtUtil.class);
        WechatAuthClient client = mock(WechatAuthClient.class);
        EmailCodeService emailCodeService = mock(EmailCodeService.class);
        when(client.exchange("one-time-code")).thenReturn(new WechatAuthClient.Session("openid-1", "union-1"));
        when(mapper.selectOne(any(Wrapper.class))).thenReturn(null);
        when(encoder.encode(any(String.class))).thenReturn("encoded-random");
        when(jwtUtil.generateToken(any(User.class))).thenReturn("jwt-token");
        AccountAuthService service = new AccountAuthService(mapper, encoder, jwtUtil, client, emailCodeService);
        UserRequests.WechatLoginRequest request = new UserRequests.WechatLoginRequest();
        request.setCode("one-time-code");
        request.setNickname("微信体验员");

        Map<String, Object> result = service.loginWithWechat(request);

        ArgumentCaptor<User> captor = ArgumentCaptor.forClass(User.class);
        verify(mapper).insert(captor.capture());
        User created = captor.getValue();
        assertTrue(created.getUsername().startsWith("wx_"));
        assertEquals("openid-1", created.getWechatOpenid());
        assertEquals("微信体验员", created.getNickname());
        assertEquals("encoded-random", created.getPassword());
        assertEquals("jwt-token", result.get("token"));
    }

    @Test
    void shouldIncrementTokenVersionWhenPasswordReset() {
        UserMapper mapper = mock(UserMapper.class);
        PasswordEncoder encoder = mock(PasswordEncoder.class);
        JwtUtil jwtUtil = mock(JwtUtil.class);
        WechatAuthClient client = mock(WechatAuthClient.class);
        EmailCodeService emailCodeService = mock(EmailCodeService.class);
        User user = new User();
        user.setId(7L);
        user.setEmail("user@example.com");
        user.setTokenVersion(3);
        when(emailCodeService.normalizeEmail("user@example.com")).thenReturn("user@example.com");
        when(mapper.selectOne(any(Wrapper.class))).thenReturn(user);
        when(encoder.encode("newpass1")).thenReturn("new-hash");
        AccountAuthService service = new AccountAuthService(mapper, encoder, jwtUtil, client, emailCodeService);
        UserRequests.ResetPasswordRequest request = new UserRequests.ResetPasswordRequest();
        request.setEmail("user@example.com");
        request.setCode("123456");
        request.setNewPassword("newpass1");

        service.resetPassword(request);

        assertEquals(4, user.getTokenVersion());
        assertEquals("new-hash", user.getPassword());
        verify(emailCodeService).verifyAndConsume("user@example.com", "RESET_PASSWORD", "123456");
        verify(mapper).updateById(user);
    }

    @Test
    void shouldBindWechatToExistingUsernameAccount() {
        UserMapper mapper = mock(UserMapper.class);
        PasswordEncoder encoder = mock(PasswordEncoder.class);
        JwtUtil jwtUtil = mock(JwtUtil.class);
        WechatAuthClient client = mock(WechatAuthClient.class);
        EmailCodeService emailCodeService = mock(EmailCodeService.class);
        User user = new User();
        user.setId(7L);
        when(mapper.selectById(7L)).thenReturn(user);
        when(mapper.selectOne(any(Wrapper.class))).thenReturn(null);
        when(client.exchange("bind-code")).thenReturn(new WechatAuthClient.Session("openid-new", "union-new"));
        UserRequests.BindWechatRequest request = new UserRequests.BindWechatRequest();
        request.setCode("bind-code");
        AccountAuthService service = new AccountAuthService(mapper, encoder, jwtUtil, client, emailCodeService);

        User bound = service.bindWechat(7L, request);

        assertEquals("openid-new", bound.getWechatOpenid());
        assertTrue(bound.isWechatBound());
        verify(mapper).updateById(user);
        verifyNoInteractions(encoder, jwtUtil);
    }
}
