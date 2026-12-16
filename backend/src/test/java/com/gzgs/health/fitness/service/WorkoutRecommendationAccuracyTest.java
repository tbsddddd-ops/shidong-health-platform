package com.gzgs.health.fitness.service;

import com.baomidou.mybatisplus.core.conditions.Wrapper;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.gzgs.health.fitness.entity.ExerciseDictionary;
import com.gzgs.health.fitness.entity.FitnessRecord;
import com.gzgs.health.fitness.mapper.ExerciseDictionaryMapper;
import com.gzgs.health.fitness.mapper.FitnessRecordMapper;
import com.gzgs.health.recommendation.service.GoldBenchmarkCases;
import com.gzgs.health.user.entity.User;
import com.gzgs.health.user.mapper.UserMapper;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.math.BigDecimal;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class WorkoutRecommendationAccuracyTest {
    private static final ObjectMapper MAPPER = new ObjectMapper();
    @Mock private ExerciseDictionaryMapper exerciseMapper;
    @Mock private FitnessRecordMapper fitnessRecordMapper;
    @Mock private UserMapper userMapper;

    @Test
    void shouldPassNinetyNinePercentWorkoutCaseGate() throws Exception {
        FitnessService service = new FitnessService(exerciseMapper, fitnessRecordMapper, userMapper);
        int passed = 0;
        int hardErrors = 0;
        double precision5 = 0;
        double recall5 = 0;
        double f15 = 0;
        double ndcg5 = 0;
        List<String> failures = new ArrayList<String>();
        List<Map<String, Object>> review = new ArrayList<Map<String, Object>>();

        for (GoldBenchmarkCases.WorkoutCase testCase : GoldBenchmarkCases.workoutCases()) {
            User user = new User();
            user.setId(7L); user.setFitnessGoal(testCase.goal); user.setActivityLevel(testCase.activity);
            List<ExerciseDictionary> exercises = exercises(testCase.goal);
            when(userMapper.selectById(7L)).thenReturn(user);
            when(exerciseMapper.selectList(any(Wrapper.class))).thenReturn(exercises);
            when(fitnessRecordMapper.selectList(any(Wrapper.class))).thenReturn(
                    testCase.fatigued ? fatigueRecords() : new ArrayList<FitnessRecord>());

            Map<String, Object> plan = service.suggestPlan(7L);
            List<Map<String, Object>> items = maps(plan.get("items"));
            List<String> requiredTypes = expectedTypes(testCase.goal, (Integer) plan.get("trainingDays"));
            List<String> actualTrainingTypes = new ArrayList<String>();
            Map<String, ExerciseDictionary> exerciseById = byId(exercises);
            boolean suitable = true;
            boolean intensitySafe = true;
            boolean uniqueTraining = true;
            List<String> trainingNames = new ArrayList<String>();
            for (Map<String, Object> item : items) {
                if (!"恢复".equals(item.get("type"))) {
                    actualTrainingTypes.add(String.valueOf(item.get("type")));
                    if (trainingNames.contains(item.get("exerciseName"))) uniqueTraining = false;
                    trainingNames.add(String.valueOf(item.get("exerciseName")));
                    ExerciseDictionary exercise = exerciseById.get(String.valueOf(item.get("exerciseId")));
                    suitable &= exercise != null && exercise.getSuitableGoals().contains(testCase.goal);
                    int intensity = ((Number) item.get("intensityLevel")).intValue();
                    if (testCase.fatigued) intensitySafe &= intensity <= 2;
                }
            }
            boolean frequency = ((Integer) plan.get("trainingDays")) == expectedTrainingCount(testCase.activity)
                    && ((Integer) plan.get("recoveryDays")) == expectedRecoveryCount(testCase.activity, testCase.fatigued);
            boolean distribution = counts(actualTrainingTypes).equals(counts(requiredTypes));
            boolean adjusted = !testCase.fatigued || Boolean.TRUE.equals(plan.get("adjusted"));
            boolean correct = suitable && intensitySafe && uniqueTraining && frequency && distribution && adjusted;
            if (!suitable) hardErrors++;
            if (correct) passed++;
            else failures.add("case=" + testCase.id + ", goal=" + testCase.goal + ", activity=" + testCase.activity
                    + ", fatigued=" + testCase.fatigued + ", suitable=" + suitable + ", intensity=" + intensitySafe
                    + ", unique=" + uniqueTraining + ", frequency=" + frequency + ", distribution=" + distribution
                    + ", adjusted=" + adjusted + ", items=" + items);

            List<String> remainingExpected = new ArrayList<String>(requiredTypes);
            int relevant = 0;
            double dcg = 0;
            for (int index = 0; index < Math.min(5, items.size()); index++) {
                String type = String.valueOf(items.get(index).get("type"));
                if (remainingExpected.remove(type)) {
                    relevant++;
                    dcg += 1.0 / (Math.log(index + 2) / Math.log(2));
                }
            }
            double p = relevant / 5.0;
            double r = requiredTypes.isEmpty() ? 1 : (requiredTypes.size() - remainingExpected.size())
                    / (double) requiredTypes.size();
            double f = p + r == 0 ? 0 : 2 * p * r / (p + r);
            double ideal = 0;
            for (int index = 0; index < Math.min(5, requiredTypes.size()); index++) {
                ideal += 1.0 / (Math.log(index + 2) / Math.log(2));
            }
            precision5 += p; recall5 += r; f15 += f; ndcg5 += ideal == 0 ? 0 : dcg / ideal;

            if (GoldBenchmarkCases.workoutReviewSample().stream().anyMatch(item -> item.id == testCase.id)) {
                Map<String, Object> row = new LinkedHashMap<String, Object>();
                row.put("id", testCase.id); row.put("goal", testCase.goal); row.put("activity", testCase.activity);
                row.put("fatigued", testCase.fatigued); row.put("expectedTypes", requiredTypes);
                row.put("actualTypes", actualTrainingTypes); row.put("passed", correct);
                review.add(row);
            }
        }

        int total = GoldBenchmarkCases.workoutCases().size();
        Map<String, Object> metrics = new LinkedHashMap<String, Object>();
        metrics.put("total", total); metrics.put("passed", passed); metrics.put("accuracy", passed / (double) total);
        metrics.put("hardConstraintErrors", hardErrors); metrics.put("precisionAt5", precision5 / total);
        metrics.put("recallAt5", recall5 / total); metrics.put("f1At5", f15 / total);
        metrics.put("ndcgAt5", ndcg5 / total); metrics.put("failures", failures);
        Path output = Paths.get("target", "recommendation-eval"); Files.createDirectories(output);
        MAPPER.writeValue(output.resolve("workout-metrics.json").toFile(), metrics);
        MAPPER.writeValue(output.resolve("workout-review.json").toFile(), review);

        assertEquals(0, hardErrors, "运动目标适配与恢复安全必须零错误：" + metrics);
        assertTrue(passed >= 119, "运动案例准确率未达到119/120：" + metrics);
    }

    private int expectedTrainingCount(String activity) {
        if ("久坐".equals(activity)) return 2;
        if ("轻度活动".equals(activity)) return 3;
        if ("中度活动".equals(activity)) return 4;
        return 5;
    }

    private int expectedRecoveryCount(String activity, boolean fatigued) {
        if ("极高活动".equals(activity)) return 2;
        return fatigued ? 2 : 1;
    }

    private List<String> expectedTypes(String goal, int count) {
        String[] types;
        if ("增肌".equals(goal)) types = new String[]{"力量", "力量", "有氧", "力量", "柔韧"};
        else if ("减脂".equals(goal)) types = new String[]{"力量", "有氧", "力量", "有氧", "柔韧"};
        else types = new String[]{"力量", "有氧", "柔韧", "有氧", "力量"};
        return new ArrayList<String>(Arrays.asList(types).subList(0, count));
    }

    private Map<String, Integer> counts(List<String> values) {
        Map<String, Integer> counts = new HashMap<String, Integer>();
        for (String value : values) counts.put(value, counts.containsKey(value) ? counts.get(value) + 1 : 1);
        return counts;
    }

    private List<ExerciseDictionary> exercises(String goal) {
        List<ExerciseDictionary> list = new ArrayList<ExerciseDictionary>();
        for (int index = 1; index <= 3; index++) list.add(exercise((long) index, "力量-" + goal + index, "力量", goal, 3));
        for (int index = 1; index <= 2; index++) list.add(exercise(10L + index, "有氧-" + goal + index, "有氧", goal, 3));
        for (int index = 1; index <= 2; index++) list.add(exercise(20L + index, "柔韧-" + goal + index, "柔韧", goal, 1));
        list.add(exercise(30L, "恢复-" + goal, "恢复", goal, 1));
        return list;
    }

    private ExerciseDictionary exercise(Long id, String name, String type, String goal, int intensity) {
        ExerciseDictionary exercise = new ExerciseDictionary();
        exercise.setId(id); exercise.setName(name); exercise.setType(type); exercise.setIntensityLevel(intensity);
        exercise.setMetValue(new BigDecimal("4.0")); exercise.setSuitableGoals("[\"" + goal + "\"]");
        exercise.setStatus(1); return exercise;
    }

    private Map<String, ExerciseDictionary> byId(List<ExerciseDictionary> list) {
        Map<String, ExerciseDictionary> result = new HashMap<String, ExerciseDictionary>();
        for (ExerciseDictionary item : list) result.put(String.valueOf(item.getId()), item);
        return result;
    }

    private List<FitnessRecord> fatigueRecords() {
        List<FitnessRecord> records = new ArrayList<FitnessRecord>();
        for (int index = 0; index < 3; index++) {
            FitnessRecord record = new FitnessRecord();
            record.setUserId(7L); record.setRecordDate(LocalDate.now().minusDays(2 - index));
            record.setEmotionTags("[\"工作疲惫\"]"); record.setDurationMinutes(30); record.setIntensityLevel(3);
            record.setRpe(4); record.setMuscleSoreness(4); record.setSleepHours(new BigDecimal("5.5"));
            records.add(record);
        }
        return records;
    }

    @SuppressWarnings("unchecked")
    private List<Map<String, Object>> maps(Object value) { return (List<Map<String, Object>>) value; }
}
