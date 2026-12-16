package com.gzgs.health.recommendation.service;

import com.baomidou.mybatisplus.core.conditions.Wrapper;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.gzgs.health.common.JsonUtils;
import com.gzgs.health.diet.entity.FoodDictionary;
import com.gzgs.health.diet.mapper.DietRecordMapper;
import com.gzgs.health.diet.mapper.FoodDictionaryMapper;
import com.gzgs.health.diet.service.DietService;
import com.gzgs.health.fitness.mapper.FitnessRecordMapper;
import com.gzgs.health.recommendation.entity.FoodInteraction;
import com.gzgs.health.recommendation.mapper.RecommendationMapper;
import com.gzgs.health.recommendation.rag.KnowledgeBaseLoader;
import com.gzgs.health.recommendation.rag.LlmClient;
import com.gzgs.health.recommendation.rag.PlannedDish;
import com.gzgs.health.recommendation.rag.RagRecommendationService;
import com.gzgs.health.user.entity.User;
import com.gzgs.health.user.mapper.UserMapper;
import org.junit.jupiter.api.BeforeEach;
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
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class DietRecommendationAccuracyTest {
    private static final LocalDate DATE = LocalDate.of(2026, 12, 14);
    private static final ObjectMapper MAPPER = new ObjectMapper();

    @Mock private RecommendationMapper recommendationMapper;
    @Mock private FoodDictionaryMapper foodMapper;
    @Mock private DietRecordMapper dietRecordMapper;
    @Mock private FitnessRecordMapper fitnessRecordMapper;
    @Mock private UserMapper userMapper;
    @Mock private DietService dietService;
    private RecommendationService service;

    @BeforeEach
    void setUp() {
        when(foodMapper.selectList(any(Wrapper.class))).thenReturn(GoldFoodFixtures.load());
        RagRecommendationService rag = new RagRecommendationService(foodMapper, new KnowledgeBaseLoader(),
                new LlmClient("", "", "", 1000));
        service = new RecommendationService(recommendationMapper, foodMapper, dietRecordMapper,
                fitnessRecordMapper, userMapper, dietService, rag);
    }

    @Test
    void shouldPassNinetyNinePercentDietCaseGate() throws Exception {
        int passed = 0;
        int hardConstraintErrors = 0;
        List<String> failures = new ArrayList<String>();
        List<Map<String, Object>> reviewRows = new ArrayList<Map<String, Object>>();
        double precision5 = 0;
        double recall5 = 0;
        double f15 = 0;
        double ndcg5 = 0;

        for (GoldBenchmarkCases.DietCase testCase : GoldBenchmarkCases.dietCases()) {
            User user = user(testCase);
            when(userMapper.selectById(7L)).thenReturn(user);
            when(dietService.calculateTarget(eq(7L), any(LocalDate.class))).thenReturn(target(testCase));
            when(recommendationMapper.selectInteractions()).thenReturn(interactions(testCase));

            Map<String, Object> plan = service.dailyPlan(7L, DATE);
            List<PlannedDish> dishes = allDishes(plan);
            Map<?, ?> checks = (Map<?, ?>) plan.get("ruleChecks");
            Set<String> types = new HashSet<String>();
            Set<String> ingredients = new HashSet<String>();
            for (PlannedDish dish : dishes) {
                types.add(dish.getDishType());
                for (PlannedDish.Ingredient ingredient : dish.getIngredients()) ingredients.add(ingredient.getFoodName());
            }

            boolean safety = testCase.allergies.isEmpty()
                    || testCase.allergies.stream().noneMatch(ingredients::contains);
            if (!safety) hardConstraintErrors++;
            boolean rules = true;
            for (String key : Arrays.asList("caloriesWithin20Percent", "proteinSufficient", "fatWithinRange",
                    "mealDiversity", "allergyFiltered")) {
                rules &= Boolean.TRUE.equals(checks.get(key));
            }
            boolean complete = types.containsAll(testCase.requiredDishTypes);
            boolean correct = safety && rules && complete;
            if (correct) passed++;
            else failures.add("case=" + testCase.id + ", goal=" + testCase.goal + ", warm=" + testCase.warmStart
                    + ", allergy=" + testCase.allergies + ", rules=" + checks + ", totals=" + plan.get("totals")
                    + ", types=" + types);

            List<PlannedDish> top5 = dishes.subList(0, Math.min(5, dishes.size()));
            int relevant = 0;
            Set<String> recalled = new LinkedHashSet<String>();
            double dcg = 0;
            for (int index = 0; index < top5.size(); index++) {
                String type = top5.get(index).getDishType();
                if (testCase.requiredDishTypes.contains(type) && recalled.add(type)) {
                    relevant++;
                    dcg += 1.0 / (Math.log(index + 2) / Math.log(2));
                }
            }
            double p = relevant / 5.0;
            double r = recalled.size() / (double) testCase.requiredDishTypes.size();
            double f = p + r == 0 ? 0 : 2 * p * r / (p + r);
            double ideal = 0;
            for (int index = 0; index < Math.min(5, testCase.requiredDishTypes.size()); index++) {
                ideal += 1.0 / (Math.log(index + 2) / Math.log(2));
            }
            precision5 += p;
            recall5 += r;
            f15 += f;
            ndcg5 += ideal == 0 ? 0 : dcg / ideal;

            if (GoldBenchmarkCases.dietReviewSample().stream().anyMatch(item -> item.id == testCase.id)) {
                Map<String, Object> row = new LinkedHashMap<String, Object>();
                row.put("id", testCase.id); row.put("goal", testCase.goal); row.put("warmStart", testCase.warmStart);
                row.put("trainingDay", testCase.trainingDay); row.put("preference", testCase.preference);
                row.put("allergies", testCase.allergies); row.put("requiredDishTypes", testCase.requiredDishTypes);
                row.put("actualDishTypes", types); row.put("rulesPassed", rules); row.put("safetyPassed", safety);
                reviewRows.add(row);
            }
        }

        int total = GoldBenchmarkCases.dietCases().size();
        Map<String, Object> metrics = new LinkedHashMap<String, Object>();
        metrics.put("total", total); metrics.put("passed", passed);
        metrics.put("accuracy", passed / (double) total);
        metrics.put("hardConstraintErrors", hardConstraintErrors);
        metrics.put("precisionAt5", precision5 / total);
        metrics.put("recallAt5", recall5 / total);
        metrics.put("f1At5", f15 / total);
        metrics.put("ndcgAt5", ndcg5 / total);
        metrics.put("failures", failures);
        Path output = Paths.get("target", "recommendation-eval");
        Files.createDirectories(output);
        MAPPER.writeValue(output.resolve("diet-metrics.json").toFile(), metrics);
        MAPPER.writeValue(output.resolve("diet-review.json").toFile(), reviewRows);

        assertEquals(0, hardConstraintErrors, "过敏/忌口硬约束必须零错误：" + metrics);
        assertTrue(passed >= 238, "饮食案例准确率未达到238/240：" + metrics);
    }

    private User user(GoldBenchmarkCases.DietCase testCase) {
        User user = new User();
        user.setId(7L); user.setHeight(BigDecimal.valueOf(175)); user.setWeight(BigDecimal.valueOf(70));
        user.setFitnessGoal(testCase.goal); user.setActivityLevel("中度活动");
        user.setDietaryPreferences(JsonUtils.toJson(Arrays.asList(testCase.preference)));
        user.setAllergies(JsonUtils.toJson(testCase.allergies)); user.setBodyMetricHistory("[]");
        return user;
    }

    private Map<String, Object> target(GoldBenchmarkCases.DietCase testCase) {
        Map<String, Object> target = new HashMap<String, Object>();
        target.put("calories", BigDecimal.valueOf(testCase.calories));
        target.put("protein", BigDecimal.valueOf(testCase.protein));
        target.put("fat", BigDecimal.valueOf(testCase.fat));
        target.put("carbs", BigDecimal.valueOf(testCase.carbs));
        return target;
    }

    private List<FoodInteraction> interactions(GoldBenchmarkCases.DietCase testCase) {
        if (!testCase.warmStart) return new ArrayList<FoodInteraction>();
        return Arrays.asList(interaction(7L, 1L, 300), interaction(99L, 1L, 200),
                interaction(99L, 2L, 180), interaction(99L, 3L, 160), interaction(99L, 14L, 120));
    }

    private FoodInteraction interaction(Long userId, Long foodId, double score) {
        FoodInteraction item = new FoodInteraction(); item.setUserId(userId); item.setFoodId(foodId);
        item.setScore(BigDecimal.valueOf(score)); return item;
    }

    @SuppressWarnings("unchecked")
    private List<PlannedDish> allDishes(Map<String, Object> plan) {
        List<PlannedDish> result = new ArrayList<PlannedDish>();
        Map<String, List<PlannedDish>> dishes = (Map<String, List<PlannedDish>>) plan.get("dishes");
        for (List<PlannedDish> meal : dishes.values()) result.addAll(meal);
        return result;
    }

}
