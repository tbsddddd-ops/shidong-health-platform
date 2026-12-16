package com.gzgs.health.user.controller;

import com.gzgs.health.common.ApiResponse;
import com.gzgs.health.common.BusinessException;
import com.gzgs.health.security.UserContext;
import com.gzgs.health.user.entity.CommunityPost;
import com.gzgs.health.user.entity.UserRequests;
import com.gzgs.health.user.service.CommunityService;
import com.gzgs.health.user.service.CommunityReportService;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.beans.factory.annotation.Value;

import javax.validation.Valid;
import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api/user/community")
public class CommunityController {
    private final CommunityService communityService;
    private final CommunityReportService reportService;
    @Value("${community.enabled:true}")
    private boolean enabled = true;

    public CommunityController(CommunityService communityService, CommunityReportService reportService) {
        this.communityService = communityService;
        this.reportService = reportService;
    }

    @GetMapping("/posts")
    public ApiResponse<List<Map<String, Object>>> posts() {
        requireEnabled();
        return ApiResponse.success(communityService.listForUser(UserContext.getUserId()));
    }

    @PostMapping("/posts")
    public ApiResponse<CommunityPost> create(@Valid @RequestBody UserRequests.PostRequest request) {
        requireEnabled();
        return ApiResponse.success("动态已提交审核", communityService.create(UserContext.getUserId(), request.getContent()));
    }

    @PostMapping("/posts/{id}/comments")
    public ApiResponse<CommunityPost> comment(@PathVariable Long id,
                                               @Valid @RequestBody UserRequests.CommentRequest request) {
        requireEnabled();
        return ApiResponse.success("评论成功", communityService.addComment(id, UserContext.getUserId(), request.getContent()));
    }

    @DeleteMapping("/posts/{id}")
    public ApiResponse<Void> delete(@PathVariable Long id) {
        requireEnabled();
        communityService.delete(id, UserContext.getUserId(), false);
        return ApiResponse.success("删除成功", null);
    }

    @PostMapping("/posts/{id}/reports")
    public ApiResponse<Void> report(@PathVariable Long id,
                                    @Valid @RequestBody UserRequests.ReportRequest request) {
        requireEnabled();
        reportService.report(id, UserContext.getUserId(), request.getReason());
        return ApiResponse.success("举报已提交", null);
    }

    private void requireEnabled() {
        if (!enabled) throw new BusinessException(503, "社区功能暂未开放");
    }
}
