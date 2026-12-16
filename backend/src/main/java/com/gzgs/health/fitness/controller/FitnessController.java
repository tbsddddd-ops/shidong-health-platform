package com.gzgs.health.fitness.controller;

import com.gzgs.health.common.ApiResponse;
import com.gzgs.health.fitness.entity.ExerciseDictionary;
import com.gzgs.health.fitness.entity.FitnessRecord;
import com.gzgs.health.fitness.entity.FitnessRequests;
import com.gzgs.health.fitness.service.FitnessService;
import com.gzgs.health.security.UserContext;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import javax.validation.Valid;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api/fitness")
public class FitnessController {
    private final FitnessService fitnessService;

    public FitnessController(FitnessService fitnessService) {
        this.fitnessService = fitnessService;
    }

    @GetMapping("/exercises")
    public ApiResponse<List<ExerciseDictionary>> exercises(@RequestParam(required = false) String keyword) {
        return ApiResponse.success(fitnessService.exercises(keyword));
    }

    @GetMapping("/plan")
    public ApiResponse<List<FitnessRequests.PlanItem>> plan() {
        return ApiResponse.success(fitnessService.getPlan(UserContext.getUserId()));
    }

    @GetMapping("/plan/suggestion")
    public ApiResponse<Map<String, Object>> planSuggestion() {
        return ApiResponse.success(fitnessService.suggestPlan(UserContext.getUserId()));
    }

    @PutMapping("/plan")
    public ApiResponse<List<FitnessRequests.PlanItem>> updatePlan(
            @Valid @RequestBody FitnessRequests.PlanRequest request) {
        return ApiResponse.success("健身计划已保存", fitnessService.updatePlan(UserContext.getUserId(), request));
    }

    @GetMapping("/records")
    public ApiResponse<List<Map<String, Object>>> records(
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate start,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate end) {
        return ApiResponse.success(fitnessService.recordViews(
                fitnessService.records(UserContext.getUserId(), start, end)));
    }

    @PostMapping("/records")
    public ApiResponse<Map<String, Object>> add(@Valid @RequestBody FitnessRequests.RecordRequest request) {
        return ApiResponse.success("运动打卡成功", fitnessService.add(UserContext.getUserId(), request));
    }

    @PutMapping("/records/{id}")
    public ApiResponse<Map<String, Object>> update(@PathVariable Long id,
                                                    @Valid @RequestBody FitnessRequests.UpdateRequest request) {
        return ApiResponse.success("运动记录已更新",
                fitnessService.recordView(fitnessService.update(UserContext.getUserId(), id, request)));
    }

    @DeleteMapping("/records/{id}")
    public ApiResponse<Void> delete(@PathVariable Long id) {
        fitnessService.delete(UserContext.getUserId(), id);
        return ApiResponse.success("删除成功", null);
    }

    @GetMapping("/adjustment")
    public ApiResponse<Map<String, Object>> adjustment() {
        return ApiResponse.success(fitnessService.adjustment(UserContext.getUserId()));
    }

    @GetMapping("/summary")
    public ApiResponse<List<Map<String, Object>>> summary(
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate start,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate end) {
        LocalDate endDate = end == null ? LocalDate.now() : end;
        LocalDate startDate = start == null ? endDate.minusDays(6) : start;
        return ApiResponse.success(fitnessService.dailySummary(UserContext.getUserId(), startDate, endDate));
    }
}
