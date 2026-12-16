package com.gzgs.health.user.controller;

import com.gzgs.health.common.ApiResponse;
import com.gzgs.health.user.entity.UserRequests;
import com.gzgs.health.user.service.CommunityService;
import com.gzgs.health.user.service.UserService;
import com.gzgs.health.user.service.CommunityReportService;
import com.gzgs.health.security.UserContext;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import javax.validation.Valid;

@RestController
@RequestMapping("/api/user/admin")
public class AdminController {
    private final UserService userService;
    private final CommunityService communityService;
    private final CommunityReportService reportService;

    public AdminController(UserService userService, CommunityService communityService,
                           CommunityReportService reportService) {
        this.userService = userService;
        this.communityService = communityService;
        this.reportService = reportService;
    }

    @GetMapping("/users")
    public ApiResponse<Object> users(@RequestParam(required = false) String keyword,
                                     @RequestParam(required = false) Integer page,
                                     @RequestParam(required = false) Integer pageSize) {
        if (page == null && pageSize == null) {
            return ApiResponse.success(userService.listUsers(keyword));
        }
        return ApiResponse.success(userService.listUsersPage(keyword,
                page == null ? 1 : page, pageSize == null ? 20 : pageSize));
    }

    @PutMapping("/users/{id}/status")
    public ApiResponse<Void> setUserStatus(@PathVariable Long id,
                                            @Valid @RequestBody UserRequests.StatusRequest request) {
        userService.setStatus(id, request.getStatus());
        return ApiResponse.success("用户状态已更新", null);
    }

    @GetMapping("/posts")
    public ApiResponse<Object> posts(@RequestParam(required = false) String status,
                                     @RequestParam(required = false) Integer page,
                                     @RequestParam(required = false) Integer pageSize) {
        if (page == null && pageSize == null) {
            return ApiResponse.success(communityService.listForAdmin(status));
        }
        return ApiResponse.success(communityService.listForAdminPage(status,
                page == null ? 1 : page, pageSize == null ? 20 : pageSize));
    }

    @PutMapping("/posts/{id}/audit")
    public ApiResponse<Void> audit(@PathVariable Long id,
                                   @Valid @RequestBody UserRequests.AuditRequest request) {
        communityService.audit(id, request.getStatus(), request.getRemark());
        return ApiResponse.success("审核完成", null);
    }

    @GetMapping("/community/reports")
    public ApiResponse<Object> reports(@RequestParam(required = false) String status) {
        return ApiResponse.success(reportService.list(status));
    }

    @PutMapping("/community/reports/{id}")
    public ApiResponse<Void> handleReport(@PathVariable Long id,
                                          @Valid @RequestBody UserRequests.ReportHandleRequest request) {
        reportService.handle(id, request.getStatus(), UserContext.getUserId());
        return ApiResponse.success("举报已处理", null);
    }
}
