package com.gzgs.health.recommendation.controller;

import com.gzgs.health.common.ApiResponse;
import com.gzgs.health.recommendation.entity.RecommendationRequests;
import com.gzgs.health.recommendation.rag.RagRecommendationService;
import com.gzgs.health.recommendation.service.RecommendationChatService;
import com.gzgs.health.recommendation.service.RecommendationService;
import com.gzgs.health.security.UserContext;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import javax.validation.Valid;
import java.time.LocalDate;
import java.util.Map;

@RestController
@RequestMapping("/api/recommendation")
public class RecommendationController {
    private final RecommendationService recommendationService;
    private final RagRecommendationService ragRecommendationService;
    private final RecommendationChatService recommendationChatService;

    public RecommendationController(RecommendationService recommendationService,
                                    RagRecommendationService ragRecommendationService,
                                    RecommendationChatService recommendationChatService) {
        this.recommendationService = recommendationService;
        this.ragRecommendationService = ragRecommendationService;
        this.recommendationChatService = recommendationChatService;
    }

    @GetMapping("/daily")
    public ApiResponse<Map<String, Object>> daily(
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate date) {
        return ApiResponse.success(recommendationService.dailyPlan(UserContext.getUserId(), date));
    }

    @GetMapping("/recovery")
    public ApiResponse<Map<String, Object>> recovery(@RequestParam(defaultValue = "7") int days) {
        return ApiResponse.success(recommendationService.recoveryAnalysis(UserContext.getUserId(), days));
    }

    @GetMapping("/plateau")
    public ApiResponse<Map<String, Object>> plateau() {
        return ApiResponse.success(recommendationService.plateau(UserContext.getUserId()));
    }

    @GetMapping("/knowledge")
    public ApiResponse<Map<String, Object>> knowledge(@RequestParam(required = false) String keyword,
                                                      @RequestParam(defaultValue = "5") int top) {
        return ApiResponse.success(ragRecommendationService.search(keyword, top));
    }

    @PostMapping("/chat")
    public ApiResponse<Map<String, Object>> chat(@Valid @RequestBody RecommendationRequests.ChatRequest request) {
        return ApiResponse.success("已按你的描述更新推荐", recommendationChatService.chat(UserContext.getUserId(), request));
    }
}
