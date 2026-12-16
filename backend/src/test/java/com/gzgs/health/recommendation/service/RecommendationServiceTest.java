package com.gzgs.health.recommendation.service;

import com.baomidou.mybatisplus.core.conditions.Wrapper;
import com.gzgs.health.diet.entity.DietRecord;
import com.gzgs.health.diet.entity.FoodDictionary;
import com.gzgs.health.diet.mapper.DietRecordMapper;
import com.gzgs.health.diet.mapper.FoodDictionaryMapper;
import com.gzgs.health.diet.service.DietService;
import com.gzgs.health.fitness.entity.FitnessRecord;
import com.gzgs.health.fitness.mapper.FitnessRecordMapper;
import com.gzgs.health.recommendation.entity.RecommendationItem;
import com.gzgs.health.recommendation.mapper.RecommendationMapper;
import com.gzgs.health.recommendation.rag.KnowledgeBaseLoader;
import com.gzgs.health.recommendation.rag.LlmClient;
import com.gzgs.health.recommendation.rag.RagRecommendationService;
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
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class RecommendationServiceTest {
    @Mock private RecommendationMapper recommendationMapper;
    @Mock private FoodDictionaryMapper foodMapper;
    @Mock private DietRecordMapper dietRecordMapper;
    @Mock private FitnessRecordMapper fitnessRecordMapper;
    @Mock private UserMapper userMapper;
    @Mock private DietService dietService;
    private RecommendationService recommendationService;
    private RagRecommendationService ragService;

    @BeforeEach
    void setUp() {
        ragService = new RagRecommendationService(foodMapper, new KnowledgeBaseLoader(), new LlmClient("", "", "", 1000));
        recommendationService = new RecommendationService(recommendationMapper, foodMapper, dietRecordMapper,
                fitnessRecordMapper, userMapper, dietService, ragService);
    }

    @Test
    void shouldCalculateCosineSimilarityForCollaborativeFiltering() {
        Map<Long, Double> left = new HashMap<Long, Double>();
        left.put(1L, 2.0); left.put(2L, 1.0);
        Map<Long, Double> right = new HashMap<Long, Double>();
        right.put(1L, 1.0); right.put(2L, 2.0);
        assertEquals(0.8, RecommendationService.cosine(left, right), 0.0001);
        assertEquals(0.0, RecommendationService.cosine(left, new HashMap<Long, Double>()), 0.0001);
    }

    @Test
    void shouldUseColdStartAndFilterAllergies() {
        User user = user();
        Map<String, Object> target = target();
        when(userMapper.selectById(7L)).thenReturn(user);
        when(dietService.calculateTarget(7L, LocalDate.of(2026, 9, 14))).thenReturn(target);
        when(recommendationMapper.selectInteractions()).thenReturn(new ArrayList<com.gzgs.health.recommendation.entity.FoodInteraction>());
        List<FoodDictionary> foods = Arrays.asList(
                food(1L, "糙米饭", "主食", 116, 2.6, 0.9, 25.6),
                food(2L, "燕麦粥", "主食", 68, 2.4, 1.4, 12),
                food(3L, "低脂牛奶", "乳制品", 42, 3.4, 1, 5),
                food(4L, "苹果", "水果", 52, 0.3, 0.2, 14),
                food(5L, "香蕉", "水果", 89, 1.1, 0.3, 22.8),
                food(6L, "鸡胸肉", "蛋白质", 165, 31, 3.6, 0),
                food(7L, "虾仁", "蛋白质", 93, 18.6, 0.8, 2.8),
                food(8L, "西兰花", "蔬菜", 34, 2.8, 0.4, 6.6),
                food(9L, "菠菜", "蔬菜", 23, 2.9, 0.4, 3.6)
        );
        when(foodMapper.selectList(any(Wrapper.class))).thenReturn(foods);
        when(foodMapper.selectById(anyLong())).thenAnswer(invocation -> {
            Long id = invocation.getArgument(0);
            return foods.stream().filter(item -> item.getId().equals(id)).findFirst().orElse(null);
        });

        Map<String, Object> result = recommendationService.dailyPlan(7L, LocalDate.of(2026, 9, 14));
        assertTrue((Boolean) result.get("coldStart"));
        assertTrue(String.valueOf(result.get("method")).contains("偏好与营养规则"));
        Map<String, List<RecommendationItem>> meals = (Map<String, List<RecommendationItem>>) result.get("meals");
        assertNotNull(meals);
        assertFalse(meals.values().stream().flatMap(List::stream).anyMatch(item -> "虾仁".equals(item.getFoodName())));
        Map<String, Object> checks = (Map<String, Object>) result.get("ruleChecks");
        assertEquals(true, checks.get("allergyFiltered"));
        assertTrue(((List<?>) meals.get("早餐")).size() > 0);
    }

    @Test
    void shouldNotLabelOwnHistoryAsCollaborativeWithoutNeighbors() {
        User user = user();
        user.setAllergies("[]");
        when(userMapper.selectById(7L)).thenReturn(user);
        when(dietService.calculateTarget(7L, LocalDate.of(2026, 9, 14))).thenReturn(target());
        com.gzgs.health.recommendation.entity.FoodInteraction own =
                new com.gzgs.health.recommendation.entity.FoodInteraction();
        own.setUserId(7L);
        own.setFoodId(1L);
        own.setScore(BigDecimal.valueOf(100));
        when(recommendationMapper.selectInteractions()).thenReturn(Arrays.asList(own));
        List<FoodDictionary> foods = Arrays.asList(
                food(1L, "糙米饭", "主食", 116, 2.6, 0.9, 25.6),
                food(2L, "燕麦粥", "主食", 68, 2.4, 1.4, 12),
                food(3L, "低脂牛奶", "乳制品", 42, 3.4, 1, 5),
                food(4L, "苹果", "水果", 52, 0.3, 0.2, 14),
                food(5L, "香蕉", "水果", 89, 1.1, 0.3, 22.8),
                food(6L, "鸡胸肉", "蛋白质", 165, 31, 3.6, 0),
                food(7L, "西兰花", "蔬菜", 34, 2.8, 0.4, 6.6),
                food(8L, "菠菜", "蔬菜", 23, 2.9, 0.4, 3.6));
        when(foodMapper.selectList(any(Wrapper.class))).thenReturn(foods);
        when(foodMapper.selectById(anyLong())).thenAnswer(invocation -> foods.stream()
                .filter(item -> item.getId().equals(invocation.getArgument(0))).findFirst().orElse(null));

        Map<String, Object> result = recommendationService.dailyPlan(7L, LocalDate.of(2026, 9, 14));
        assertTrue((Boolean) result.get("coldStart"));
        assertTrue(String.valueOf(result.get("method")).contains("无有效协同邻居"));
    }

    @Test
    void shouldAnalyzeSleepNutritionAndFatigue() {
        List<DietRecord> diets = new ArrayList<DietRecord>();
        List<FitnessRecord> fitness = new ArrayList<FitnessRecord>();
        for (int i = 0; i < 3; i++) {
            DietRecord diet = new DietRecord();
            diet.setRecordDate(LocalDate.now().minusDays(i)); diet.setCalories(BigDecimal.valueOf(1800 + i * 100));
            diets.add(diet);
            FitnessRecord record = new FitnessRecord();
            record.setRecordDate(LocalDate.now().minusDays(i)); record.setSleepHours(BigDecimal.valueOf(7 - i * 0.5));
            record.setRpe(2 + i); record.setMuscleSoreness(1 + i);
            fitness.add(record);
        }
        when(dietRecordMapper.selectList(any(Wrapper.class))).thenReturn(diets);
        when(fitnessRecordMapper.selectList(any(Wrapper.class))).thenReturn(fitness);

        Map<String, Object> result = recommendationService.recoveryAnalysis(7L, 3);
        assertEquals(3, ((List<?>) result.get("dates")).size());
        assertNotNull(((Map<?, ?>) result.get("correlations")).get("sleepAndFatigue"));
        assertNotNull(((Map<?, ?>) result.get("correlations")).get("nutritionAndFatigue"));
        assertNotNull(((Map<?, ?>) result.get("correlations")).get("sleepAndNutrition"));
    }

    @Test
    void shouldNotCorrelateAcrossDaysWithoutPairedData() {
        DietRecord diet = new DietRecord();
        diet.setRecordDate(LocalDate.now());
        diet.setCalories(BigDecimal.valueOf(1800));
        FitnessRecord fitness = new FitnessRecord();
        fitness.setRecordDate(LocalDate.now());
        fitness.setSleepHours(BigDecimal.valueOf(7));
        fitness.setRpe(4);
        fitness.setMuscleSoreness(4);
        when(dietRecordMapper.selectList(any(Wrapper.class))).thenReturn(Arrays.asList(diet));
        when(fitnessRecordMapper.selectList(any(Wrapper.class))).thenReturn(Arrays.asList(fitness));

        Map<String, Object> result = recommendationService.recoveryAnalysis(7L, 3);
        Map<?, ?> correlations = (Map<?, ?>) result.get("correlations");
        assertEquals(null, correlations.get("sleepAndFatigue"));
        assertEquals(null, correlations.get("nutritionAndFatigue"));
        assertEquals(null, correlations.get("sleepAndNutrition"));
    }

    @Test
    void shouldDetectPlateauFromBodyMetricHistory() {
        User user = user();
        String now = LocalDate.now().toString();
        String earlier = LocalDate.now().minusDays(13).toString();
        user.setBodyMetricHistory("[{\"date\":\"" + earlier + "\",\"weight\":70.0,\"bodyFat\":20.0}," +
                "{\"date\":\"" + now + "\",\"weight\":70.1,\"bodyFat\":20.1}]");
        when(userMapper.selectById(7L)).thenReturn(user);

        Map<String, Object> result = recommendationService.plateau(7L);
        assertTrue((Boolean) result.get("triggered"));
        assertTrue((Boolean) result.get("weightPlateau"));
        assertTrue(((List<?>) result.get("suggestions")).size() >= 2);
    }

    @Test
    void shouldNotTreatOneWeekOfMeasurementsAsTwoWeekPlateau() {
        User user = user();
        String now = LocalDate.now().toString();
        String earlier = LocalDate.now().minusDays(7).toString();
        user.setBodyMetricHistory("[{\"date\":\"" + earlier + "\",\"weight\":70.0,\"bodyFat\":20.0}," +
                "{\"date\":\"" + now + "\",\"weight\":70.1,\"bodyFat\":20.1}]");
        when(userMapper.selectById(7L)).thenReturn(user);

        Map<String, Object> result = recommendationService.plateau(7L);
        assertFalse((Boolean) result.get("triggered"));
    }

    private User user() {
        User user = new User();
        user.setId(7L); user.setFitnessGoal("维持"); user.setDietaryPreferences("[\"清淡\"]"); user.setAllergies("[\"虾\"]");
        user.setBodyMetricHistory("[]");
        return user;
    }

    private Map<String, Object> target() {
        Map<String, Object> target = new HashMap<String, Object>();
        target.put("calories", BigDecimal.valueOf(1800)); target.put("protein", BigDecimal.valueOf(112.5));
        target.put("fat", BigDecimal.valueOf(50)); target.put("carbs", BigDecimal.valueOf(225));
        target.put("trainingDay", false); target.put("carbAdjustment", "休息日下调10%");
        return target;
    }

    private FoodDictionary food(Long id, String name, String category, double calories, double protein, double fat, double carbs) {
        FoodDictionary food = new FoodDictionary();
        food.setId(id); food.setName(name); food.setCategory(category); food.setCuisine("通用"); food.setTaste("清淡");
        food.setCalories(BigDecimal.valueOf(calories)); food.setProtein(BigDecimal.valueOf(protein));
        food.setFat(BigDecimal.valueOf(fat)); food.setCarbs(BigDecimal.valueOf(carbs));
        food.setSuitableGoals("[\"维持\",\"减脂\"]"); food.setStatus(1); food.setIsTemplate(0);
        return food;
    }
}

