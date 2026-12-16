package com.gzgs.health.user.controller;

import com.gzgs.health.common.ApiResponse;
import com.gzgs.health.common.BusinessException;
import com.gzgs.health.security.LoginAttemptGuard;
import com.gzgs.health.user.entity.User;
import com.gzgs.health.user.entity.UserRequests;
import com.gzgs.health.user.service.UserService;
import com.gzgs.health.user.service.AccountAuthService;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import javax.servlet.http.HttpServletRequest;
import javax.validation.Valid;
import java.util.Locale;
import java.util.Map;

@RestController
@RequestMapping("/api/user/auth")
public class AuthController {
    private final UserService userService;
    private final LoginAttemptGuard loginAttemptGuard;
    private final AccountAuthService accountAuthService;

    public AuthController(UserService userService, LoginAttemptGuard loginAttemptGuard,
                          AccountAuthService accountAuthService) {
        this.userService = userService;
        this.loginAttemptGuard = loginAttemptGuard;
        this.accountAuthService = accountAuthService;
    }

    @PostMapping("/register")
    public ApiResponse<User> register(@Valid @RequestBody UserRequests.RegisterRequest request) {
        return ApiResponse.success("注册成功", userService.register(request));
    }

    @PostMapping("/login")
    public ApiResponse<Map<String, Object>> login(@Valid @RequestBody UserRequests.LoginRequest request,
                                                   HttpServletRequest servletRequest) {
        String address = servletRequest.getRemoteAddr() == null ? "unknown" : servletRequest.getRemoteAddr();
        String username = request.getUsername() == null ? "" : request.getUsername().trim().toLowerCase(Locale.ROOT);
        String key = address + "|" + username;
        loginAttemptGuard.checkAllowed(key);
        try {
            Map<String, Object> result = userService.login(request);
            loginAttemptGuard.onSuccess(key);
            return ApiResponse.success("登录成功", result);
        } catch (BusinessException exception) {
            loginAttemptGuard.onFailure(key);
            throw exception;
        }
    }

    @PostMapping("/wechat")
    public ApiResponse<Map<String, Object>> wechat(@Valid @RequestBody UserRequests.WechatLoginRequest request) {
        return ApiResponse.success("微信登录成功", accountAuthService.loginWithWechat(request));
    }

    @PostMapping("/email/code")
    public ApiResponse<Void> sendResetCode(@Valid @RequestBody UserRequests.EmailCodeRequest request) {
        if (!"RESET_PASSWORD".equals(request.getPurpose())) {
            throw new BusinessException("该入口只用于找回密码");
        }
        accountAuthService.sendResetCode(request.getEmail());
        return ApiResponse.success("验证码已发送", null);
    }

    @PostMapping("/password/reset")
    public ApiResponse<Void> resetPassword(@Valid @RequestBody UserRequests.ResetPasswordRequest request) {
        accountAuthService.resetPassword(request);
        return ApiResponse.success("密码已重置，请使用新密码登录", null);
    }
}
