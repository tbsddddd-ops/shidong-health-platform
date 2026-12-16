package com.gzgs.health.user.controller;

import com.gzgs.health.common.ApiResponse;
import com.gzgs.health.security.UserContext;
import com.gzgs.health.user.entity.User;
import com.gzgs.health.user.entity.UserRequests;
import com.gzgs.health.user.service.DashboardService;
import com.gzgs.health.user.service.UserService;
import com.gzgs.health.user.service.AccountAuthService;
import com.gzgs.health.user.service.AccountDeletionService;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import javax.validation.Valid;
import java.util.Map;

@RestController
@RequestMapping("/api/user")
public class UserController {
    private final UserService userService;
    private final DashboardService dashboardService;
    private final AccountAuthService accountAuthService;
    private final AccountDeletionService accountDeletionService;

    public UserController(UserService userService, DashboardService dashboardService,
                          AccountAuthService accountAuthService, AccountDeletionService accountDeletionService) {
        this.userService = userService;
        this.dashboardService = dashboardService;
        this.accountAuthService = accountAuthService;
        this.accountDeletionService = accountDeletionService;
    }

    @GetMapping("/me")
    public ApiResponse<User> me() {
        return ApiResponse.success(userService.getRequiredUser(UserContext.getUserId()));
    }

    @PutMapping("/me")
    public ApiResponse<User> update(@Valid @RequestBody UserRequests.ProfileRequest request) {
        return ApiResponse.success("个人健康档案已更新", userService.updateProfile(UserContext.getUserId(), request));
    }

    @GetMapping("/dashboard")
    public ApiResponse<Map<String, Object>> dashboard(@RequestParam(defaultValue = "7") int days) {
        return ApiResponse.success(dashboardService.overview(UserContext.getUserId(), days));
    }

    @PostMapping("/me/email/code")
    public ApiResponse<Void> sendBindEmailCode(@Valid @RequestBody UserRequests.EmailCodeRequest request) {
        accountAuthService.sendBindEmailCode(UserContext.getUserId(), request.getEmail());
        return ApiResponse.success("验证码已发送", null);
    }

    @PutMapping("/me/email")
    public ApiResponse<User> bindEmail(@Valid @RequestBody UserRequests.BindEmailRequest request) {
        return ApiResponse.success("邮箱已绑定", accountAuthService.bindEmail(UserContext.getUserId(), request));
    }

    @PostMapping("/me/wechat")
    public ApiResponse<User> bindWechat(@Valid @RequestBody UserRequests.BindWechatRequest request) {
        return ApiResponse.success("微信已绑定", accountAuthService.bindWechat(UserContext.getUserId(), request));
    }

    @DeleteMapping("/me")
    public ApiResponse<Map<String, Object>> deleteAccount() {
        return ApiResponse.success("账号及个人数据已删除",
                accountDeletionService.deleteAccount(UserContext.getUserId()));
    }
}
