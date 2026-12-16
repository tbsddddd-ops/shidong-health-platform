package com.gzgs.health.user.service;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.fasterxml.jackson.core.type.TypeReference;
import com.gzgs.health.common.JsonUtils;
import com.gzgs.health.diet.entity.DietRecord;
import com.gzgs.health.diet.mapper.DietRecordMapper;
import com.gzgs.health.fitness.service.FitnessService;
import com.gzgs.health.recommendation.service.RecommendationService;
import com.gzgs.health.user.entity.User;
import com.gzgs.health.user.mapper.UserMapper;
import org.springframework.stereotype.Service;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

@Service
public class DashboardService {
    private final UserMapper userMapper;
    private final DietRecordMapper dietRecordMapper;
    private final FitnessService fitnessService;
    private final RecommendationService recommendationService;
    private final UserService userService;

    public DashboardService(UserMapper userMapper, DietRecordMapper dietRecordMapper,
                            FitnessService fitnessService, RecommendationService recommendationService,
                            UserService userService) {
        this.userMapper = userMapper;
        this.dietRecordMapper = dietRecordMapper;
        this.fitnessService = fitnessService;
        this.recommendationService = recommendationService;
        this.userService = userService;
    }

    public Map<String, Object> overview(Long userId, int days) {
        userService.recordDailyMetric(userId);
        int range = Math.max(7, Math.min(30, days));
        LocalDate end = LocalDate.now();
        LocalDate start = end.minusDays(range - 1L);
        User user = userMapper.selectById(userId);
        List<DietRecord> records = dietRecordMapper.selectList(new LambdaQueryWrapper<DietRecord>()
                .eq(DietRecord::getUserId, userId).ge(DietRecord::getRecordDate, start).le(DietRecord::getRecordDate, end)
                .orderByAsc(DietRecord::getRecordDate));
        List<Map<String, Object>> nutritionTrend = new ArrayList<Map<String, Object>>();
        for (LocalDate date = start; !date.isAfter(end); date = date.plusDays(1)) {
            BigDecimal calories = BigDecimal.ZERO;
            BigDecimal protein = BigDecimal.ZERO;
            BigDecimal fat = BigDecimal.ZERO;
            BigDecimal carbs = BigDecimal.ZERO;
            for (DietRecord record : records) {
                if (date.equals(record.getRecordDate())) {
                    calories = calories.add(record.getCalories());
                    protein = protein.add(record.getProtein());
                    fat = fat.add(record.getFat());
                    carbs = carbs.add(record.getCarbs());
                }
            }
            Map<String, Object> day = new LinkedHashMap<String, Object>();
            day.put("date", date);
            day.put("calories", calories);
            day.put("protein", protein);
            day.put("fat", fat);
            day.put("carbs", carbs);
            nutritionTrend.add(day);
        }
        Map<String, Object> result = new LinkedHashMap<String, Object>();
        result.put("user", user);
        result.put("nutritionTrend", nutritionTrend);
        result.put("fitnessTrend", fitnessService.dailySummary(userId, start, end));
        result.put("bodyTrend", JsonUtils.read(user.getBodyMetricHistory(),
                new TypeReference<List<Map<String, Object>>>() { }, new ArrayList<Map<String, Object>>()));
        result.put("trainingAdjustment", fitnessService.adjustment(userId));
        result.put("plateau", recommendationService.plateau(userId));
        return result;
    }
}
