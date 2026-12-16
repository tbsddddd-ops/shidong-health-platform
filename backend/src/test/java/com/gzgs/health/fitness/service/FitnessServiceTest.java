package com.gzgs.health.fitness.service;

import com.baomidou.mybatisplus.core.conditions.Wrapper;
import com.gzgs.health.fitness.entity.ExerciseDictionary;
import com.gzgs.health.fitness.entity.FitnessRecord;
import com.gzgs.health.fitness.entity.FitnessRequests;
import com.gzgs.health.fitness.mapper.ExerciseDictionaryMapper;
import com.gzgs.health.fitness.mapper.FitnessRecordMapper;
import com.gzgs.health.user.entity.User;
import com.gzgs.health.user.mapper.UserMapper;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class FitnessServiceTest {
    @Mock private ExerciseDictionaryMapper exerciseMapper;
    @Mock private FitnessRecordMapper fitnessRecordMapper;
    @Mock private UserMapper userMapper;
    private FitnessService fitnessService;

    @BeforeEach
    void setUp() { fitnessService = new FitnessService(exerciseMapper, fitnessRecordMapper, userMapper); }

    @Test
    void shouldCalculateExerciseCaloriesByMetWeightAndDuration() {
        ExerciseDictionary exercise = new ExerciseDictionary();
        exercise.setId(3L); exercise.setName("慢跑"); exercise.setMetValue(new BigDecimal("7.0")); exercise.setStatus(1);
        User user = new User();
        user.setId(7L); user.setWeight(new BigDecimal("70")); user.setFitnessPlan("[]");
        when(exerciseMapper.selectById(3L)).thenReturn(exercise);
        when(userMapper.selectById(7L)).thenReturn(user);
        when(fitnessRecordMapper.selectList(any(Wrapper.class))).thenReturn(new ArrayList<FitnessRecord>());

        FitnessRequests.RecordRequest request = new FitnessRequests.RecordRequest();
        request.setExerciseId(3L); request.setDurationMinutes(30); request.setIntensityLevel(3);
        request.setRpe(4); request.setMuscleSoreness(2); request.setSleepHours(new BigDecimal("7.5"));
        request.setRecordDate(LocalDate.of(2026, 9, 14)); request.setEmotionTags(Arrays.asList("状态良好"));

        Map<String, Object> result = fitnessService.add(7L, request);
        Map<?, ?> record = (Map<?, ?>) result.get("record");
        assertEquals(new BigDecimal("257.25"), record.get("caloriesBurned"));
        assertEquals(Arrays.asList("状态良好"), record.get("emotionTags"));
        assertNotNull(result.get("nutritionReminder"));
    }

    @Test
    void shouldLowerIntensityAndAddRecoveryDayAfterThreeFatigueDays() {
        List<FitnessRecord> records = new ArrayList<FitnessRecord>();
        for (int i = 0; i < 3; i++) {
            FitnessRecord record = new FitnessRecord();
            record.setUserId(7L); record.setRecordDate(LocalDate.of(2026, 9, 12 + i)); record.setEmotionTags("[\"工作疲惫\"]");
            records.add(record);
        }
        when(fitnessRecordMapper.selectList(any(Wrapper.class))).thenReturn(records);

        Map<String, Object> result = fitnessService.adjustment(7L);
        assertTrue((Boolean) result.get("needsAdjustment"));
        assertEquals(1, result.get("intensityReduction"));
        assertEquals(1, result.get("additionalRecoveryDays"));
        assertTrue(String.valueOf(result.get("message")).contains("连续3天疲惫"));
    }

    @Test
    void shouldNotAdjustWithoutThreeConsecutiveFatigueDays() {
        FitnessRecord first = new FitnessRecord();
        first.setUserId(7L); first.setRecordDate(LocalDate.of(2026, 9, 12)); first.setEmotionTags("[\"疲惫\"]");
        FitnessRecord second = new FitnessRecord();
        second.setUserId(7L); second.setRecordDate(LocalDate.of(2026, 9, 14)); second.setEmotionTags("[\"疲惫\"]");
        when(fitnessRecordMapper.selectList(any(Wrapper.class))).thenReturn(Arrays.asList(first, second));

        Map<String, Object> result = fitnessService.adjustment(7L);
        assertFalse((Boolean) result.get("needsAdjustment"));
        assertEquals(0, result.get("intensityReduction"));
    }

    @Test
    void shouldSuggestGoalMatchedWeeklyPlanFromExistingProfile() {
        User user = new User();
        user.setId(7L); user.setFitnessGoal("减脂"); user.setActivityLevel("中度活动");
        when(userMapper.selectById(7L)).thenReturn(user);
        when(exerciseMapper.selectList(any(Wrapper.class))).thenReturn(suggestionExercises());

        Map<String, Object> result = fitnessService.suggestPlan(7L);
        List<Map<String, Object>> items = maps(result.get("items"));

        assertEquals("减脂", result.get("fitnessGoal"));
        assertEquals(4, result.get("trainingDays"));
        assertEquals(1, result.get("recoveryDays"));
        assertEquals(5, items.size());
        assertEquals(2, countType(items, "力量"));
        assertEquals(2, countType(items, "有氧"));
        assertEquals(1, countType(items, "恢复"));
    }

    @Test
    void shouldReduceIntensityAndAddRecoveryAfterFatigue() {
        User user = new User();
        user.setId(7L); user.setFitnessGoal("增肌"); user.setActivityLevel("轻度活动");
        when(userMapper.selectById(7L)).thenReturn(user);
        when(exerciseMapper.selectList(any(Wrapper.class))).thenReturn(suggestionExercises());
        when(fitnessRecordMapper.selectList(any(Wrapper.class))).thenReturn(fatigueRecords());

        Map<String, Object> result = fitnessService.suggestPlan(7L);
        List<Map<String, Object>> items = maps(result.get("items"));

        assertTrue((Boolean) result.get("adjusted"));
        assertEquals(2, result.get("recoveryDays"));
        for (Map<String, Object> item : items) {
            assertTrue(((Number) item.get("intensityLevel")).intValue() <= 2,
                    "疲劳调整后训练强度应下降：" + item);
        }
        assertTrue(String.valueOf(result.get("safetyNotes")).contains("恢复评分偏低"));
    }

    @SuppressWarnings("unchecked")
    private List<Map<String, Object>> maps(Object value) {
        return (List<Map<String, Object>>) value;
    }

    private int countType(List<Map<String, Object>> items, String type) {
        int count = 0;
        for (Map<String, Object> item : items) if (type.equals(item.get("type"))) count++;
        return count;
    }

    private List<FitnessRecord> fatigueRecords() {
        List<FitnessRecord> records = new ArrayList<FitnessRecord>();
        for (int index = 0; index < 3; index++) {
            FitnessRecord record = new FitnessRecord();
            record.setUserId(7L);
            record.setRecordDate(LocalDate.now().minusDays(2 - index));
            record.setEmotionTags("[\"工作疲惫\"]");
            record.setDurationMinutes(30);
            record.setIntensityLevel(3);
            record.setRpe(4);
            record.setMuscleSoreness(4);
            record.setSleepHours(new BigDecimal("5.5"));
            records.add(record);
        }
        return records;
    }

    private List<ExerciseDictionary> suggestionExercises() {
        List<ExerciseDictionary> exercises = new ArrayList<ExerciseDictionary>();
        exercises.add(exercise(1L, "力量训练", "力量", 3));
        exercises.add(exercise(2L, "深蹲", "力量", 3));
        exercises.add(exercise(3L, "卧推", "力量", 3));
        exercises.add(exercise(4L, "慢跑", "有氧", 3));
        exercises.add(exercise(5L, "骑行", "有氧", 3));
        exercises.add(exercise(6L, "游泳", "有氧", 3));
        exercises.add(exercise(7L, "瑜伽", "柔韧", 1));
        exercises.add(exercise(8L, "拉伸", "柔韧", 1));
        exercises.add(exercise(9L, "主动恢复", "恢复", 1));
        return exercises;
    }

    private ExerciseDictionary exercise(Long id, String name, String type, int intensity) {
        ExerciseDictionary exercise = new ExerciseDictionary();
        exercise.setId(id); exercise.setName(name); exercise.setType(type);
        exercise.setIntensityLevel(intensity); exercise.setMetValue(new BigDecimal("3.0"));
        exercise.setSuitableGoals("[\"增肌\",\"减脂\",\"维持\"]");
        exercise.setStatus(1);
        return exercise;
    }
}
