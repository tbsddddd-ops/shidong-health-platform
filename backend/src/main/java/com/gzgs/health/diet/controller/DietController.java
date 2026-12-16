package com.gzgs.health.diet.controller;

import com.gzgs.health.common.ApiResponse;
import com.gzgs.health.diet.entity.DietRecord;
import com.gzgs.health.diet.entity.DietRequests;
import com.gzgs.health.diet.entity.FoodDictionary;
import com.gzgs.health.diet.service.DietService;
import com.gzgs.health.diet.service.DietVisionService;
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
@RequestMapping("/api/diet")
public class DietController {
    private final DietService dietService;
    private final DietVisionService dietVisionService;

    public DietController(DietService dietService, DietVisionService dietVisionService) {
        this.dietService = dietService;
        this.dietVisionService = dietVisionService;
    }

    @GetMapping("/foods")
    public ApiResponse<List<FoodDictionary>> foods(@RequestParam(required = false) String keyword,
                                                   @RequestParam(required = false) Boolean templates,
                                                   @RequestParam(required = false) Integer limit) {
        return ApiResponse.success(dietService.foods(keyword, templates, limit));
    }

    @GetMapping("/records")
    public ApiResponse<List<DietRecord>> records(
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate start,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate end) {
        return ApiResponse.success(dietService.records(UserContext.getUserId(), start, end));
    }

    @PostMapping("/records")
    public ApiResponse<DietRecord> add(@Valid @RequestBody DietRequests.RecordRequest request) {
        return ApiResponse.success("饮食记录已保存", dietService.add(UserContext.getUserId(), request));
    }

    @PutMapping("/records/{id}")
    public ApiResponse<DietRecord> update(@PathVariable Long id,
                                           @Valid @RequestBody DietRequests.UpdateRequest request) {
        return ApiResponse.success("饮食记录已更新", dietService.update(UserContext.getUserId(), id, request));
    }

    @DeleteMapping("/records/{id}")
    public ApiResponse<Void> delete(@PathVariable Long id) {
        dietService.delete(UserContext.getUserId(), id);
        return ApiResponse.success("删除成功", null);
    }

    @PostMapping("/records/{id}/clone")
    public ApiResponse<DietRecord> cloneRecord(@PathVariable Long id,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate targetDate) {
        return ApiResponse.success("饮食记录已克隆", dietService.cloneRecord(UserContext.getUserId(), id, targetDate));
    }

    @PostMapping("/templates/{id}/apply")
    public ApiResponse<List<DietRecord>> applyTemplate(@PathVariable Long id,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate date,
            @RequestParam String mealType) {
        return ApiResponse.success("套餐已录入", dietService.applyTemplate(UserContext.getUserId(), id, date, mealType));
    }

    @GetMapping("/report")
    public ApiResponse<Map<String, Object>> report(
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate date) {
        return ApiResponse.success(dietService.dailyReport(UserContext.getUserId(), date));
    }

    /** 拍照识图：识别照片中的食物并直接写入饮食记录，返回写入结果供小程序端展示与撤销。 */
    @PostMapping("/vision")
    public ApiResponse<Map<String, Object>> vision(@Valid @RequestBody DietRequests.VisionRequest request) {
        return ApiResponse.success("识别完成", dietVisionService.analyze(UserContext.getUserId(), request));
    }
}
